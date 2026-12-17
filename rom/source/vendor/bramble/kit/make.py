#!/usr/bin/env python3
"""Writes the shared app style. Every Bramble app takes its theme from here, so they all match.
Android needs a separate copy of a theme for each family of base themes; this keeps the copies the same."""
import pathlib
K = pathlib.Path(__file__).resolve().parent / 'res'
H = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Written by make.py. Edit that, not this. -->\n'
N = 'xmlns:android="http://schemas.android.com/apk/res/android"'
def w(p, s): (K / p).parent.mkdir(parents=True, exist_ok=True); (K / p).write_text(H + s)
def colors(d): return '<resources>\n' + ''.join(f'    <color name="bramble_{k}">{v}</color>\n' for k, v in d.items()) + '</resources>\n'

BLUE = dict(blue='#0092CC', bar_top='#1392D6', bar_bottom='#0A6CA8', tabs_top='#2B2B2B', tabs_bottom='#101010', tab_off='#B4B4B4', go='#2E9E4F', stop='#D9261C')
w('values/colors.xml', colors({**BLUE, 'accent': '#0078AD', 'accent_text': '#FFFFFF', 'tint': '#D6ECF7', 'tint_text': '#00344D', 'page': '#FFFFFF', 'panel': '#F2F2F2', 'panel_high': '#E6E6E6',
    'text': '#262626', 'text_dim': '#666666', 'line': '#DCDCDC', 'outline': '#8A8A8A', 'error': '#C4201A'}))
w('values-night/colors.xml', colors({'accent': '#33ADE0', 'accent_text': '#00151F', 'tint': '#0B3B52', 'tint_text': '#D6ECF7', 'page': '#121212', 'panel': '#1E1E1E', 'panel_high': '#2B2B2B',
    'text': '#FAFAFA', 'text_dim': '#B4B4B4', 'line': '#383838', 'outline': '#8A8A8A', 'error': '#FF6B61'}))
DARK = {'accent': '#33ADE0', 'accent_text': '#00151F', 'tint': '#0B3B52', 'tint_text': '#D6ECF7', 'page': '#0A0A0A', 'panel': '#1A1A1A', 'panel_high': '#2B2B2B', 'text': '#FAFAFA', 'text_dim': '#B4B4B4', 'line': '#383838', 'outline': '#8A8A8A', 'error': '#FF6B61'}
w('values/colors_dark.xml', colors({'dark_' + k: v for k, v in DARK.items()}))

grad = lambda a, b: f'<shape {N} android:shape="rectangle">\n    <gradient android:angle="270" android:startColor="@color/bramble_{a}" android:endColor="@color/bramble_{b}" />\n</shape>\n'
w('values/dimens.xml', '<resources>\n    <dimen name="bramble_bar">52dp</dimen>\n    <dimen name="bramble_tabs">56dp</dimen>\n    <dimen name="bramble_row">56dp</dimen>\n</resources>\n')
w('drawable/bramble_title_bar.xml', grad('bar_top', 'bar_bottom'))
w('drawable/bramble_tab_bar.xml', grad('tabs_top', 'tabs_bottom'))
w('drawable/bramble_tab_line.xml', f'<shape {N} android:shape="rectangle">\n    <size android:height="3dp" />\n    <solid android:color="@color/bramble_blue" />\n</shape>\n')
w('drawable/bramble_tab_on.xml', f'''<!-- A blue line over the tab you're on, like the Phone app -->
<selector {N}>
    <item android:state_checked="true">
        <layer-list>
            <item android:gravity="top" android:height="3dp" android:drawable="@color/bramble_blue" />
        </layer-list>
    </item>
    <item android:drawable="@android:color/transparent" />
</selector>
''')
w('drawable/bramble_switch_track.xml', f'<shape {N} android:shape="rectangle">\n    <size android:width="52dp" android:height="28dp" />\n    <solid android:color="@android:color/white" />\n    <corners android:radius="4dp" />\n</shape>\n')
w('drawable/bramble_switch_thumb.xml', f'''<layer-list {N}>
    <item android:left="4dp" android:top="4dp" android:right="4dp" android:bottom="4dp">
        <shape android:shape="rectangle">
            <size android:width="20dp" android:height="20dp" />
            <solid android:color="@android:color/white" />
            <corners android:radius="2dp" />
        </shape>
    </item>
</layer-list>
''')
w('drawable/bramble_window.xml', f'''<!-- Blue behind the status bar, so it runs into the title bar. The page colour everywhere else. -->
<layer-list {N}>
    <item android:drawable="@color/bramble_page" />
    <item android:gravity="top" android:height="56dp" android:drawable="@color/bramble_bar_top" />
</layer-list>
''')
w('drawable/bramble_popup.xml', f'''<shape {N} android:shape="rectangle">
    <solid android:color="@color/bramble_panel" />
    <stroke android:width="1dp" android:color="@color/bramble_line" />
    <corners android:radius="2dp" />
</shape>
''')
w('drawable/bramble_divider.xml', f'<shape {N} android:shape="rectangle">\n    <size android:height="1px" />\n    <solid android:color="@color/bramble_line" />\n</shape>\n')
w('color/bramble_tab_item.xml', f'<selector {N}>\n    <item android:state_checked="true" android:color="@android:color/white" />\n    <item android:state_selected="true" android:color="@android:color/white" />\n    <item android:color="@color/bramble_tab_off" />\n</selector>\n')

I = lambda d: ''.join(f'        <item name="{k}">{v}</item>\n' for k, v in d.items())
S = lambda n, p, d: f'    <style name="{n}" parent="{p}">\n{I(d)}    </style>\n'
def palette(q):
    c = lambda k: f'@color/bramble_{q}{k}'
    return {'colorPrimary': c('accent'), 'colorOnPrimary': c('accent_text'), 'colorSecondary': c('accent'), 'colorOnSecondary': c('accent_text'), 'android:colorBackground': c('page'), 'colorOnBackground': c('text'),
            'colorSurface': c('page'), 'colorOnSurface': c('text'), 'colorError': c('error'), 'android:textColorPrimary': c('text'), 'android:textColorSecondary': c('text_dim')}
def palette3(q):
    c = lambda k: f'@color/bramble_{q}{k}'
    return {**palette(q), 'colorPrimaryContainer': c('tint'), 'colorOnPrimaryContainer': c('tint_text'), 'colorPrimaryInverse': '@color/bramble_blue', 'colorSecondaryContainer': c('tint'), 'colorOnSecondaryContainer': c('tint_text'),
            'colorTertiary': c('accent'), 'colorOnTertiary': c('accent_text'), 'colorTertiaryContainer': c('tint'), 'colorOnTertiaryContainer': c('tint_text'),
            'colorSurfaceVariant': c('panel'), 'colorOnSurfaceVariant': c('text_dim'), 'colorOutline': c('outline'), 'colorOutlineVariant': c('line'),
            'colorSurfaceBright': c('page'), 'colorSurfaceDim': c('panel_high'), 'colorSurfaceContainerLowest': c('page'), 'colorSurfaceContainerLow': c('panel'), 'colorSurfaceContainer': c('panel'),
            'colorSurfaceContainerHigh': c('panel'), 'colorSurfaceContainerHighest': c('panel_high')}
CORNERS = {'ExtraSmall': 2, 'Small': 2, 'Medium': 4, 'Large': 4, 'ExtraLarge': 4}
BARS = {'android:statusBarColor': '@android:color/transparent', 'android:navigationBarColor': '@android:color/black', 'android:windowLightStatusBar': 'false', 'android:windowLightNavigationBar': 'false'}
M3 = {# Apps ask for wallpaper colours when they start. This gives them nothing, so ours stay.
      'dynamicColorThemeOverlay': '@style/ThemeOverlay.Bramble.Fixed', **{f'shapeAppearanceCorner{k}': f'@style/ShapeAppearance.Bramble.{v}' for k, v in CORNERS.items()},
      'shapeAppearanceSmallComponent': '@style/ShapeAppearance.Bramble.2', 'shapeAppearanceMediumComponent': '@style/ShapeAppearance.Bramble.4', 'shapeAppearanceLargeComponent': '@style/ShapeAppearance.Bramble.4',
      'actionBarSize': '@dimen/bramble_bar', 'materialSwitchStyle': '@style/Widget.Bramble.Switch', 'sliderStyle': '@style/Widget.Bramble.Slider', 'cardViewStyle': '@style/Widget.Bramble.PlainCard', 'popupMenuBackground': '@drawable/bramble_popup',
      'collapsingToolbarLayoutLargeStyle': '@style/Widget.Bramble.CollapsingToolbar', 'collapsingToolbarLayoutMediumStyle': '@style/Widget.Bramble.CollapsingToolbar',
      'toolbarStyle': '@style/Widget.Bramble.Toolbar', 'appBarLayoutStyle': '@style/Widget.Bramble.AppBar', 'collapsingToolbarLayoutStyle': '@style/Widget.Bramble.CollapsingToolbar',
      'bottomNavigationStyle': '@style/Widget.Bramble.Tabs', 'tabStyle': '@style/Widget.Bramble.TopTabs', 'floatingActionButtonStyle': '@style/Widget.Bramble.Fab', 'extendedFloatingActionButtonStyle': '@style/Widget.Bramble.Fab.Wide',
      'materialButtonStyle': '@style/Widget.Bramble.Button', 'borderlessButtonStyle': '@style/Widget.Bramble.Button.Text', 'buttonBarPositiveButtonStyle': '@style/Widget.Bramble.Button.Text', 'buttonBarNegativeButtonStyle': '@style/Widget.Bramble.Button.Text',
      'materialButtonTonalStyle': '@style/Widget.Bramble.Button.Tonal', 'materialButtonOutlinedStyle': '@style/Widget.Bramble.Button.Outlined',
      'materialCardViewFilledStyle': '@style/Widget.Bramble.Card', 'materialCardViewElevatedStyle': '@style/Widget.Bramble.Card', 'materialCardViewStyle': '@style/Widget.Bramble.Card', 'materialAlertDialogTheme': '@style/ThemeOverlay.Bramble.Dialog', 'alertDialogTheme': '@style/ThemeOverlay.Bramble.Dialog', 'bottomSheetDialogTheme': '@style/ThemeOverlay.Bramble.Sheet'}
s = '<resources>\n    <!-- Shapes: barely rounded -->\n'
for r in (2, 4): s += S(f'ShapeAppearance.Bramble.{r}', '', {'cornerFamily': 'rounded', 'cornerSize': f'{r}dp'})
s += S('ThemeOverlay.Bramble.Fixed', '', {'isMaterial3DynamicColorApplied': 'false'})
s += '\n    <!-- Title bar: blue, white writing -->\n'
s += S('ThemeOverlay.Bramble.Bar', '', {'colorControlNormal': '@android:color/white', 'android:colorControlNormal': '@android:color/white', 'actionMenuTextColor': '@android:color/white', 'colorOnSurface': '@android:color/white', 'colorOnSurfaceVariant': '@android:color/white', 'colorPrimary': '@android:color/white', 'colorSecondaryContainer': '#26FFFFFF', 'colorOnSecondaryContainer': '@android:color/white',
       'android:textColorPrimary': '@android:color/white', 'android:textColorSecondary': '#D9FFFFFF', 'android:textColorHint': '#B3FFFFFF'})
s += S('TextAppearance.Bramble.Title', 'TextAppearance.AppCompat.Widget.ActionBar.Title', {'android:textSize': '19sp', 'android:textColor': '@android:color/white'})
s += S('TextAppearance.Bramble.Subtitle', 'TextAppearance.AppCompat.Widget.ActionBar.Subtitle', {'android:textSize': '13sp', 'android:textColor': '#D9FFFFFF'})
s += S('Widget.Bramble.Toolbar', 'Widget.Material3.Toolbar', {'android:background': '@android:color/transparent', 'titleTextAppearance': '@style/TextAppearance.Bramble.Title', 'titleTextColor': '@android:color/white', 'subtitleTextColor': '#D9FFFFFF',
       'navigationIconTint': '@android:color/white', 'titleCentered': 'false', 'materialThemeOverlay': '@style/ThemeOverlay.Bramble.Bar', 'popupTheme': '@style/ThemeOverlay.Bramble.Popup', 'android:minHeight': '@dimen/bramble_bar', 'contentInsetStart': '16dp', 'contentInsetStartWithNavigation': '56dp'})
s += S('Widget.Bramble.Toolbar.Dark', 'Widget.Bramble.Toolbar', {'popupTheme': '@style/ThemeOverlay.Bramble.Popup.Dark'})
s += '    <!-- Menus opened from the bar go back to dark writing on a light page -->\n'
for n, q in (('', ''), ('.Dark', 'dark_')):
    s += S('ThemeOverlay.Bramble.Popup' + n, '', {'colorControlNormal': f'@color/bramble_{q}text_dim', 'android:colorControlNormal': f'@color/bramble_{q}text_dim', 'colorOnSurface': f'@color/bramble_{q}text', 'colorOnSurfaceVariant': f'@color/bramble_{q}text_dim', 'colorSurfaceContainer': f'@color/bramble_{q}panel', 'colorPrimary': f'@color/bramble_{q}accent', 'android:textColorPrimary': f'@color/bramble_{q}text', 'android:textColorSecondary': f'@color/bramble_{q}text_dim'})
s += S('Widget.Bramble.Toolbar.Bar', 'Widget.Bramble.Toolbar', {'android:background': '@drawable/bramble_title_bar', 'android:theme': '@style/ThemeOverlay.Bramble.Bar'})
s += S('Widget.Bramble.ActionBar', 'Widget.Material3.ActionBar.Solid', {'background': '@drawable/bramble_title_bar', 'titleTextStyle': '@style/TextAppearance.Bramble.Title', 'subtitleTextStyle': '@style/TextAppearance.Bramble.Subtitle', 'elevation': '0dp'})
s += S('Widget.Bramble.AppBar', 'Widget.Material3.AppBarLayout', {'android:background': '@drawable/bramble_title_bar', 'liftOnScroll': 'false', 'elevation': '0dp'})
s += S('Widget.Bramble.CollapsingToolbar', 'Widget.Design.CollapsingToolbar', {'contentScrim': '@drawable/bramble_title_bar', 'expandedTitleTextAppearance': '@style/TextAppearance.Bramble.Title', 'collapsedTitleTextAppearance': '@style/TextAppearance.Bramble.Title',
       'expandedTitleTextColor': '@android:color/white', 'collapsedTitleTextColor': '@android:color/white'})
s += '\n    <!-- Tabs along the bottom: black, white for the one you\'re on -->\n'
s += S('TextAppearance.Bramble.Tab', 'TextAppearance.AppCompat.Caption', {'android:textSize': '12sp'})
s += S('Widget.Bramble.Tabs', 'Widget.Material3.BottomNavigationView', {'android:background': '@drawable/bramble_tab_bar', 'backgroundTint': '@null', 'android:minHeight': '@dimen/bramble_tabs', 'itemBackground': '@drawable/bramble_tab_on', 'itemActiveIndicatorStyle': '@null', 'itemIconTint': '@color/bramble_tab_item', 'itemTextColor': '@color/bramble_tab_item',
       'itemTextAppearanceActive': '@style/TextAppearance.Bramble.Tab', 'itemTextAppearanceInactive': '@style/TextAppearance.Bramble.Tab', 'itemTextAppearanceActiveBoldEnabled': 'false',
       'itemPaddingTop': '6dp', 'itemPaddingBottom': '6dp', 'activeIndicatorLabelPadding': '2dp', 'labelVisibilityMode': 'labeled', 'elevation': '0dp', 'itemRippleColor': '@null'})
s += S('Widget.Bramble.TopTabs', 'Widget.Material3.TabLayout', {'android:background': '@drawable/bramble_tab_bar', 'tabTextColor': '@color/bramble_tab_off', 'tabSelectedTextColor': '@android:color/white', 'tabIconTint': '@color/bramble_tab_item',
       'tabIndicator': '@drawable/bramble_tab_line', 'tabIndicatorColor': '@color/bramble_blue', 'tabIndicatorFullWidth': 'true', 'tabIndicatorHeight': '3dp', 'tabRippleColor': '#40FFFFFF'})
s += '\n    <!-- Buttons -->\n'
s += S('Widget.Bramble.Fab', 'Widget.Material3.FloatingActionButton.Primary', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4', 'elevation': '2dp', 'backgroundTint': '?attr/colorPrimary', 'tint': '?attr/colorOnPrimary'})
s += S('Widget.Bramble.Fab.Wide', 'Widget.Material3.ExtendedFloatingActionButton.Primary', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4', 'elevation': '2dp', 'backgroundTint': '?attr/colorPrimary', 'android:textColor': '?attr/colorOnPrimary', 'iconTint': '?attr/colorOnPrimary'})
s += S('Widget.Bramble.Button', 'Widget.Material3.Button', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4'})
s += S('Widget.Bramble.Button.Text', 'Widget.Material3.Button.TextButton', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4'})
for n, b in (('Tonal', 'Widget.Material3.Button.TonalButton'), ('Outlined', 'Widget.Material3.Button.OutlinedButton')):
    s += S('Widget.Bramble.Button.' + n, b, {'shapeAppearance': '@style/ShapeAppearance.Bramble.4'})
s += '\n    <!-- Switches and sliders -->\n'
s += S('Widget.Bramble.Switch', 'Widget.Material3.CompoundButton.MaterialSwitch', {'track': '@drawable/bramble_switch_track', 'trackDecoration': '@null', 'android:thumb': '@drawable/bramble_switch_thumb', 'thumbIcon': '@null'})
s += S('Widget.Bramble.Slider', 'Widget.Material3.Slider.Legacy', {'trackHeight': '4dp', 'thumbWidth': '14dp', 'thumbHeight': '22dp', 'thumbColor': '?attr/colorPrimary'})
s += S('Widget.Bramble.PlainCard', 'CardView', {'cardCornerRadius': '2dp', 'cardElevation': '0dp', 'cardBackgroundColor': '?attr/colorSurfaceContainer'})
s += '\n    <!-- Cards, dialogs, sheets -->\n'
s += S('Widget.Bramble.Card', 'Widget.Material3.CardView.Filled', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4', 'cardBackgroundColor': '?attr/colorSurfaceContainer', 'cardElevation': '0dp'})
s += S('ThemeOverlay.Bramble.Dialog', 'ThemeOverlay.Material3.MaterialAlertDialog', {'shapeAppearanceCornerExtraLarge': '@style/ShapeAppearance.Bramble.4', 'dialogCornerRadius': '4dp', 'buttonBarPositiveButtonStyle': '@style/Widget.Bramble.Button.Text', 'buttonBarNegativeButtonStyle': '@style/Widget.Bramble.Button.Text', 'buttonBarNeutralButtonStyle': '@style/Widget.Bramble.Button.Text'})
s += S('ThemeOverlay.Bramble.Sheet', 'ThemeOverlay.Material3.BottomSheetDialog', {'bottomSheetStyle': '@style/Widget.Bramble.Sheet'})
s += S('Widget.Bramble.Sheet', 'Widget.Material3.BottomSheet.Modal', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4', 'shapeAppearanceOverlay': '@style/ShapeAppearance.Bramble.4'})
w('values/widgets.xml', s + '</resources>\n')

ACT = {'actionBarStyle': '@style/Widget.Bramble.ActionBar', 'actionBarTheme': '@style/ThemeOverlay.Bramble.Bar', 'actionBarPopupTheme': '@style/ThemeOverlay.Bramble.Popup'}
t = '<resources>\n    <!-- An app picks the one built on the base theme it used before. -->\n'
for nm, base, q, extra in (('Theme.Bramble', 'Theme.Material3.DayNight.NoActionBar', '', M3), ('Theme.Bramble.Dark', 'Theme.Material3.Dark.NoActionBar', 'dark_', M3),
        ('Theme.Bramble.ActionBar', 'Theme.Material3.DayNight', '', {**M3, **ACT}), ('Theme.Bramble.Expressive.ActionBar', 'Theme.Material3Expressive.DayNight', '', {**M3, **ACT}),
        ('Theme.Bramble.Expressive', 'Theme.Material3Expressive.DayNight.NoActionBar', '', M3), ('Theme.Bramble.Expressive.Dark', 'Theme.Material3Expressive.Dark.NoActionBar', 'dark_', M3)):
    t += S(nm, base, {**palette3(q), **extra, **BARS})
w('values/themes.xml', t + '</resources>\n')
