// Bramble's recovery menu, after BlackBerry 10.3's dark apps. By ItsRaiden, December 2026. Apache 2.0.
// It only draws, and adds a few keyboard shortcuts. Everything a menu item does is LineageOS's own code.

#include <linux/input.h>
#include <string.h>

#include <algorithm>
#include <array>
#include <memory>
#include <string>
#include <vector>

#include <android-base/properties.h>
#include <android-base/strings.h>

#include "minui/minui.h"
#include "recovery_ui/device.h"
#include "recovery_ui/screen_ui.h"

namespace {

// Letters of different widths. The picture is 96 cells in a row, and its last line holds how far each letter moves along.
class Face {
 public:
  bool Load(const char* name) {
    GRSurface* raw = nullptr;
    if (res_create_alpha_surface(name, &raw) < 0 || raw == nullptr) return false;
    std::unique_ptr<GRSurface> sheet(raw);
    const size_t cell = sheet->width / kGlyphs;
    if (cell == 0 || sheet->height < 2) return false;
    height_ = sheet->height - 1;
    const uint8_t* last = sheet->data() + height_ * sheet->row_bytes;
    for (size_t i = 0; i < kGlyphs; ++i) {
      advance_[i] = last[i * cell];
      glyphs_[i] = GRSurface::Create(cell, height_, cell, 1);
      if (!glyphs_[i]) return false;
      for (size_t y = 0; y < height_; ++y) {
        memcpy(glyphs_[i]->data() + y * cell, sheet->data() + y * sheet->row_bytes + i * cell, cell);
      }
    }
    loaded_ = true;
    return true;
  }
  bool loaded() const { return loaded_; }
  int height() const { return height_; }
  int Width(const std::string& s) const {
    int w = 0;
    for (char c : s) w += advance_[Index(c)];
    return w;
  }
  void Draw(int x, int y, const std::string& s) const {
    for (char c : s) {
      const size_t i = Index(c);
      if (c != ' ') gr_texticon(x, y, glyphs_[i].get());
      x += advance_[i];
    }
  }
  // Shortens |s| until it fits. The end stays, since that's where file names differ.
  std::string Fit(const std::string& s, int width) const {
    if (Width(s) <= width) return s;
    const std::string end = s.size() > 24 ? s.substr(s.size() - 12) : "";
    std::string start = s.substr(0, s.size() - end.size());
    while (!start.empty() && Width(start + "..." + end) > width) start.pop_back();
    return start + "..." + end;
  }

 private:
  static constexpr size_t kGlyphs = 96;
  static size_t Index(char c) { return (c < ' ' || c > '~') ? '?' - ' ' : c - ' '; }
  std::array<std::unique_ptr<GRSurface>, kGlyphs> glyphs_;
  std::array<uint8_t, kGlyphs> advance_{};
  size_t height_ = 0;
  bool loaded_ = false;
};

constexpr int kBar = 72, kRule = 4, kSide = 24, kRow = 76, kHint = 40;

void Bar() { gr_color(0x26, 0x26, 0x26, 255); }
void Blue() { gr_color(0x00, 0x92, 0xcc, 255); }
void Deep() { gr_color(0x08, 0x70, 0x99, 255); }
void White() { gr_color(0xfa, 0xfa, 0xfa, 255); }
void Grey() { gr_color(0x96, 0x96, 0x96, 255); }
void Line() { gr_color(0x2e, 0x2e, 0x2e, 255); }

}  // namespace

class BrambleUI : public ScreenRecoveryUI {
 public:
  bool Init(const std::string& locale) override {
    // The base class starts its drawing threads at the end of Init, so ours has to be ready before. The pictures can be
    // read without the screen; their colour order isn't known until it's on, so the berry waits for that.
    ready_ = title_.Load("bramble_title") && item_.Load("bramble_item") && small_.Load("bramble_small");
    return ScreenRecoveryUI::Init(locale);
  }

  // LineageOS's lines say 23.2. Ours is the version in Settings.
  void SetTitle(const std::vector<std::string>& lines) override {
    std::vector<std::string> ours;
    for (const auto& l : lines) {
      if (android::base::StartsWith(l, "Version ")) {
        const std::string v = android::base::GetProperty("ro.lineage.display.version", "");
        const size_t from = l.find('('), to = l.find(')');
        std::string s = v.empty() ? l : "BrambleOS " + v;
        if (!v.empty() && from != std::string::npos && to > from) s += ", made " + l.substr(from + 1, to - from - 1);
        ours.push_back(s);
      } else if (!android::base::StartsWith(l, "Product name") || fastbootd_logo_enabled_) {
        ours.push_back(l);
      }
    }
    ScreenRecoveryUI::SetTitle(ours);
  }

  int MenuItemHeight() const override { return ready_ ? kRow : ScreenRecoveryUI::MenuItemHeight(); }
  int MenuItemSpacing() const override { return ready_ ? 0 : ScreenRecoveryUI::MenuItemSpacing(); }

 protected:
  using ScreenRecoveryUI::SelectMenu;

  // The stock wipe screens are pictures of text. Ours are ordinary menus, so they look like the rest.
  std::unique_ptr<Menu> CreateMenu(const GRSurface* header, const std::vector<const GRSurface*>& items,
                                   const std::vector<std::string>& text_headers, const std::vector<std::string>& text_items,
                                   size_t selection) const override {
    if (!ready_) return ScreenRecoveryUI::CreateMenu(header, items, text_headers, text_items, selection);
    return CreateMenu(text_headers, text_items, selection);
  }
  std::unique_ptr<Menu> CreateMenu(const std::vector<std::string>& headers, const std::vector<std::string>& items,
                                   size_t selection) const override {
    if (!ready_) return ScreenRecoveryUI::CreateMenu(headers, items, selection);
    return std::make_unique<TextMenu>(false, 200, headers, items, selection, item_.height(), *menu_draw_funcs_);
  }

  int SelectMenu(const Point& p) override {
    if (!ready_) return ScreenRecoveryUI::SelectMenu(p);
    {
      std::lock_guard<std::mutex> lg(updateMutex);
      if (menu_ && !menu_->IsMain() && p.y() < kBar + kRule && p.x() < kBar * 2) return Device::kGoBack;
      // Below the last row there's nothing to press. The base class would count rows that are scrolled out of sight.
      if (menu_ && (p.y() < menu_start_y_ || p.y() >= menu_end_y_)) return Device::kNoAction;
    }
    return ScreenRecoveryUI::SelectMenu(p);
  }

  void draw_battery_capacity_locked() override {
    if (!ready_) ScreenRecoveryUI::draw_battery_capacity_locked();  // Ours is in the title bar.
  }

  void draw_menu_and_text_buffer_locked(const std::vector<std::string>& help) override {
    if (!ready_) return ScreenRecoveryUI::draw_menu_and_text_buffer_locked(help);
    const int w = ScreenWidth(), h = ScreenHeight();

    // A log file fills the screen, since the base class counts its pages by whole screens.
    if (!menu_ && text_ == file_viewer_text_) {
      DrawLog(0, h);
      return;
    }

    int y = TitleBar(w);
    int bottom = h;
    if (menu_) {
      // Every menu here is a TextMenu: both CreateMenu functions above make one.
      auto* menu = static_cast<TextMenu*>(menu_.get());
      y = Intro(y, w, *menu);
      bottom = h - kHint;
      menu_start_y_ = y;
      menu_->SetMenuHeight(std::max(kRow, bottom - y));
      y = Rows(y, w, *menu);
      menu_end_y_ = y;
      Bar();
      gr_fill(0, bottom, w, h);
      Grey();
      small_.Draw(kSide, bottom + (kHint - small_.height()) / 2, "Volume or N and P move.  Power or Enter picks.");
    }
    DrawLog(y + 8, bottom - 4);
  }

 private:
  int TitleBar(int w) {
    Bar();
    gr_fill(0, 0, w, kBar);
    Blue();
    gr_fill(0, kBar, w, kBar + kRule);

    int x = kSide;
    const bool sub = menu_ && !menu_->IsMain();
    if (sub) {
      // An arrow, blue when it's the one picked.
      if (menu_->selection() == -1) {
        Blue();
        gr_fill(0, 0, kBar, kBar);
      }
      White();
      for (int i = 0; i < 15; ++i) {
        gr_fill(28 + i, kBar / 2 - i - 2, 28 + i + 4, kBar / 2 - i + 2);
        gr_fill(28 + i, kBar / 2 + i - 2, 28 + i + 4, kBar / 2 + i + 2);
      }
      x = kBar + 10;
    } else if (lineage_logo_) {
      const int lw = gr_get_width(lineage_logo_.get()), lh = gr_get_height(lineage_logo_.get());
      if (lh <= kBar) {
        gr_blit(lineage_logo_.get(), 0, 0, lw, lh, x, (kBar - lh) / 2);
        x += lw + 14;
      }
    }

    int right = w - kSide;
    if (!is_battery_less) {
      const std::string b = std::to_string(batt_capacity_) + "%" + (charging_ ? " +" : "");
      right -= small_.Width(b);
      if (batt_capacity_ <= 15 && !charging_) gr_color(0xe0, 0x4a, 0x3f, 255); else White();
      small_.Draw(right, (kBar - small_.height()) / 2, b);
      right -= 16;
    }

    std::string t = fastbootd_logo_enabled_ ? "Fastboot" : "Bramble Recovery";
    if (sub) t = First(static_cast<TextMenu*>(menu_.get())->text_headers());
    White();
    title_.Draw(x, (kBar - title_.height()) / 2, title_.Fit(t, right - x));

    // How far an install has got.
    if (progressBarType == DETERMINATE && !menu_) {
      const float p = std::clamp(progressScopeStart + progress * progressScopeSize, 0.f, 1.f);
      Line();
      gr_fill(0, kBar + kRule, w, kBar + kRule + 10);
      Blue();
      if (p > 0) gr_fill(0, kBar + kRule, std::max(1, static_cast<int>(w * p)), kBar + kRule + 10);
      return kBar + kRule + 10;
    }
    return kBar + kRule;
  }

  static std::string First(const std::vector<std::string>& lines) {
    for (const auto& l : lines) {
      for (const auto& part : android::base::Split(l, "\n")) {
        const std::string t = android::base::Trim(part);
        if (!t.empty()) return t;
      }
    }
    return "";
  }

  // The version on the front page, or what a question is about.
  int Intro(int y, int w, const TextMenu& menu) {
    std::vector<std::string> lines;
    if (menu.IsMain()) {
      lines = title_lines_;
    } else {
      bool first = true;
      for (const auto& l : menu.text_headers()) {
        for (const auto& part : android::base::Split(l, "\n")) {
          const std::string t = android::base::Trim(part);
          if (t.empty()) continue;
          if (first) {
            // It's the title already, unless it had to be cut short.
            first = false;
            if (title_.Width(t) <= w - kBar - 10 - 130) continue;
          }
          lines.push_back(t);
        }
      }
    }
    if (lines.empty()) return y;
    y += 10;
    if (menu.IsMain()) Grey(); else White();
    for (const auto& l : lines) {
      std::string row;
      for (const auto& word : android::base::Split(l, " ")) {
        const std::string next = row.empty() ? word : row + " " + word;
        if (!row.empty() && small_.Width(next) > w - kSide * 2) {
          small_.Draw(kSide, y, row);
          y += small_.height() + 2;
          row = word;
        } else {
          row = next;
        }
      }
      small_.Draw(kSide, y, small_.Fit(row, w - kSide * 2));
      y += small_.height() + 2;
    }
    y += 10;
    Line();
    gr_fill(0, y - 1, w, y);
    return y;
  }

  int Rows(int y, int w, const TextMenu& menu) {
    for (size_t i = menu.MenuStart(); i < menu.MenuEnd(); ++i) {
      const bool picked = static_cast<int>(i) == menu.selection();
      if (picked) {
        if (IsLongPress()) Deep(); else Blue();
        gr_fill(0, y, w, y + kRow);
      } else {
        Line();
        gr_fill(kSide, y + kRow - 1, w, y + kRow);
      }
      White();
      item_.Draw(kSide, y + (kRow - item_.height()) / 2, item_.Fit(android::base::Trim(menu.TextItem(i)), w - kSide * 2 - 12));
      y += kRow;
    }
    // Where you are in a long list.
    const size_t shown = menu.MenuEnd() - menu.MenuStart(), all = menu.ItemsCount();
    if (shown < all && shown > 0) {
      const int area = shown * kRow, size = std::max<int>(24, area * shown / all);
      const int at = menu_start_y_ + (area - size) * static_cast<int>(menu.MenuStart()) / static_cast<int>(all - shown);
      Grey();
      gr_fill(w - 8, at, w - 2, at + size);
    }
    return y;
  }

  // The latest messages, from the bottom up.
  void DrawLog(int top, int bottom) {
    SetColor(UIElement::LOG);
    int row = text_row_;
    size_t count = 0;
    for (int ty = bottom - char_height_; ty >= top && count < text_rows_; ty -= char_height_, ++count) {
      gr_text(gr_sys_font(), margin_width_ + 8, ty, text_[row], false);
      if (--row < 0) row = text_rows_ - 1;
    }
  }

  Face title_, item_, small_;
  bool ready_ = false;
  int menu_end_y_ = 0;
};

class BrambleDevice : public Device {
 public:
  explicit BrambleDevice(RecoveryUI* ui) : Device(ui) {}

  // BlackBerry's list shortcuts, for the keyboard. Anything else keeps its usual job.
  int HandleMenuKey(int key, bool visible) override {
    if (visible) {
      switch (key) {
        case KEY_N: return kHighlightDown;
        case KEY_P: return kHighlightUp;
        case KEY_T: return kHighlightFirst;
        case KEY_B: return kHighlightLast;
        case KEY_APPSELECT:  // The Titan's recent apps key.
          return kNoAction;
      }
    }
    return Device::HandleMenuKey(key, visible);
  }
};

Device* make_device() {
  return new BrambleDevice(new BrambleUI);
}
