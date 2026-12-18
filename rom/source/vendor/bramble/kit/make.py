#!/usr/bin/env python3
"""Writes the shared app style. Every Bramble app takes its theme from here, so they all match.
Android needs a separate copy of a theme for each family of base themes; this keeps the copies the same."""
import pathlib, re
K = pathlib.Path(__file__).resolve().parent / 'res'
H = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Written by make.py. Edit that, not this. -->\n'
N = 'xmlns:android="http://schemas.android.com/apk/res/android"'
def w(p, s): (K / p).parent.mkdir(parents=True, exist_ok=True); (K / p).write_text(H + s)
def colors(d): return '<resources>\n' + ''.join(f'    <color name="bramble_{k}">{v}</color>\n' for k, v in d.items()) + '</resources>\n'

BLUE = dict(blue='#0092CC', deep='#087099', go='#779933', stop='#D9261C')
w('values/colors.xml', colors({**BLUE, 'bar_top': '#EFEFEF', 'bar_bottom': '#EFEFEF', 'bar_text': '#262626', 'bar_dim': '#5C5C5C', 'bar_line': '#D2D2D2', 'chat': '#CCE0E5', 'accent': '#0092CC', 'accent_text': '#FFFFFF', 'tint': '#CCE0E5', 'tint_text': '#00344D', 'page': '#FFFFFF', 'panel': '#F2F2F2', 'panel_high': '#E6E6E6',
    'text': '#262626', 'text_dim': '#666666', 'line': '#DCDCDC', 'outline': '#8A8A8A', 'error': '#C4201A'}))
w('values-night/colors.xml', colors({'bar_top': '#262626', 'bar_bottom': '#262626', 'bar_text': '#FAFAFA', 'bar_dim': '#B4B4B4', 'bar_line': '#464646', 'chat': '#12252B', 'accent': '#0098D6', 'accent_text': '#FFFFFF', 'tint': '#0B3B52', 'tint_text': '#D6ECF7', 'page': '#000000', 'panel': '#1E1E1E', 'panel_high': '#2B2B2B',
    'text': '#FAFAFA', 'text_dim': '#B4B4B4', 'line': '#383838', 'outline': '#8A8A8A', 'error': '#FF6B61'}))
DARK = {'bar_top': '#262626', 'bar_bottom': '#262626', 'bar_text': '#FAFAFA', 'bar_dim': '#B4B4B4', 'bar_line': '#464646', 'chat': '#12252B', 'accent': '#0098D6', 'accent_text': '#FFFFFF', 'tint': '#0B3B52', 'tint_text': '#D6ECF7', 'page': '#000000', 'panel': '#1A1A1A', 'panel_high': '#2B2B2B', 'text': '#FAFAFA', 'text_dim': '#B4B4B4', 'line': '#383838', 'outline': '#8A8A8A', 'error': '#FF6B61'}
w('values/colors_dark.xml', colors({'dark_' + k: v for k, v in DARK.items()}))

w('values/dimens.xml', '<resources>\n    <dimen name="bramble_bar">52dp</dimen>\n    <dimen name="bramble_tabs">56dp</dimen>\n    <dimen name="bramble_row">56dp</dimen>\n</resources>\n')
# BB10.3: flat bars. A title has a thin blue rule along its bottom edge. Every one has a twin for screens that are always dark.
for n, q in (('', ''), ('_dark', 'dark_')):
    w(f'drawable/bramble_title_bar{n}.xml', f'''<layer-list {N}>
    <item android:drawable="@color/bramble_{q}bar_top" />
    <item android:gravity="bottom" android:height="2dp"><shape android:shape="rectangle"><gradient android:angle="0" android:startColor="@color/bramble_deep" android:endColor="@color/bramble_blue" /></shape></item>
</layer-list>
''')
    w(f'drawable/bramble_tab_bar{n}.xml', f'<shape {N} android:shape="rectangle">\n    <solid android:color="@color/bramble_{q}bar_top" />\n</shape>\n')
    w(f'color/bramble_tab_item{n}.xml', f'<selector {N}>\n    <item android:state_checked="true" android:color="@color/bramble_blue" />\n    <item android:state_selected="true" android:color="@color/bramble_blue" />\n    <item android:color="@color/bramble_{q}bar_text" />\n</selector>\n')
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
w('drawable/bramble_switch_track.xml', f'''<shape {N} android:shape="rectangle">
    <size android:width="52dp" android:height="28dp" />
    <solid android:color="@android:color/white" />
    <corners android:radius="4dp" />
</shape>
''')
w('drawable/bramble_switch_thumb.xml', f'''<layer-list {N}>
    <item android:left="4dp" android:top="4dp" android:right="4dp" android:bottom="4dp"><shape android:shape="rectangle"><size android:width="20dp" android:height="20dp" /><solid android:color="@android:color/white" /><corners android:radius="2dp" /></shape></item>
</layer-list>
''')
w('drawable/bramble_switch_track_old.xml', '''<selector xmlns:android="http://schemas.android.com/apk/res/android">
    <item android:state_enabled="false" android:state_checked="true"><shape android:shape="rectangle"><size android:width="52dp" android:height="28dp" /><solid android:color="#600092CC" /><corners android:radius="4dp" /></shape></item>
    <item android:state_enabled="false"><shape android:shape="rectangle"><size android:width="52dp" android:height="28dp" /><solid android:color="#609A9A9A" /><corners android:radius="4dp" /></shape></item>
    <item android:state_checked="true"><shape android:shape="rectangle"><size android:width="52dp" android:height="28dp" /><solid android:color="#0092CC" /><corners android:radius="4dp" /></shape></item>
    <item><shape android:shape="rectangle"><size android:width="52dp" android:height="28dp" /><solid android:color="#9A9A9A" /><corners android:radius="4dp" /></shape></item>
</selector>
''')
w('drawable/bramble_window.xml', f'''<!-- Black behind the status bar. The page colour everywhere else. -->
<layer-list {N}>
    <item android:drawable="@color/bramble_page" />
    <item android:gravity="top" android:height="24dp" android:drawable="@android:color/black" />
</layer-list>
''')
w('drawable/bramble_popup.xml', f'''<shape {N} android:shape="rectangle">
    <solid android:color="@color/bramble_panel" />
    <stroke android:width="1dp" android:color="@color/bramble_line" />
    <corners android:radius="2dp" />
</shape>
''')
w('drawable/bramble_divider.xml', f'<shape {N} android:shape="rectangle">\n    <size android:height="1px" />\n    <solid android:color="@color/bramble_line" />\n</shape>\n')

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
BARS = {'android:statusBarColor': '@android:color/transparent', 'android:navigationBarColor': '@android:color/black', 'android:windowLightStatusBar': 'true', 'android:windowLightNavigationBar': 'false'}
M3 = {# Apps ask for wallpaper colours when they start. This gives them nothing, so ours stay.
      'dynamicColorThemeOverlay': '@style/ThemeOverlay.Bramble.Fixed', **{f'shapeAppearanceCorner{k}': f'@style/ShapeAppearance.Bramble.{v}' for k, v in CORNERS.items()},
      'shapeAppearanceSmallComponent': '@style/ShapeAppearance.Bramble.2', 'shapeAppearanceMediumComponent': '@style/ShapeAppearance.Bramble.4', 'shapeAppearanceLargeComponent': '@style/ShapeAppearance.Bramble.4',
      'actionBarSize': '@dimen/bramble_bar', 'materialSwitchStyle': '@style/Widget.Bramble.Switch', 'switchStyle': '@style/Widget.Bramble.Switch.Old', 'sliderStyle': '@style/Widget.Bramble.Slider', 'cardViewStyle': '@style/Widget.Bramble.PlainCard', 'popupMenuBackground': '@drawable/bramble_popup',
      'collapsingToolbarLayoutLargeStyle': '@style/Widget.Bramble.CollapsingToolbar', 'collapsingToolbarLayoutMediumStyle': '@style/Widget.Bramble.CollapsingToolbar',
      'toolbarStyle': '@style/Widget.Bramble.Toolbar', 'appBarLayoutStyle': '@style/Widget.Bramble.AppBar', 'collapsingToolbarLayoutStyle': '@style/Widget.Bramble.CollapsingToolbar',
      'bottomNavigationStyle': '@style/Widget.Bramble.Tabs', 'tabStyle': '@style/Widget.Bramble.TopTabs', 'floatingActionButtonStyle': '@style/Widget.Bramble.Fab', 'extendedFloatingActionButtonStyle': '@style/Widget.Bramble.Fab.Wide',
      'materialButtonStyle': '@style/Widget.Bramble.Button', 'borderlessButtonStyle': '@style/Widget.Bramble.Button.Text', 'buttonBarPositiveButtonStyle': '@style/Widget.Bramble.Button.Text', 'buttonBarNegativeButtonStyle': '@style/Widget.Bramble.Button.Text',
      'materialButtonTonalStyle': '@style/Widget.Bramble.Button.Tonal', 'materialButtonOutlinedStyle': '@style/Widget.Bramble.Button.Outlined',
      'materialCardViewFilledStyle': '@style/Widget.Bramble.Card', 'materialCardViewElevatedStyle': '@style/Widget.Bramble.Card', 'materialCardViewStyle': '@style/Widget.Bramble.Card', 'materialAlertDialogTheme': '@style/ThemeOverlay.Bramble.Dialog', 'alertDialogTheme': '@style/ThemeOverlay.Bramble.Dialog', 'bottomSheetDialogTheme': '@style/ThemeOverlay.Bramble.Sheet'}
s = '<resources>\n    <!-- Shapes: barely rounded -->\n'
for r in (2, 4): s += S(f'ShapeAppearance.Bramble.{r}', '', {'cornerFamily': 'rounded', 'cornerSize': f'{r}dp'})
s += S('ShapeAppearance.Bramble.Round', '', {'cornerFamily': 'rounded', 'cornerSize': '50%'})
s += S('ThemeOverlay.Bramble.Fixed', '', {'isMaterial3DynamicColorApplied': 'false'})
bars = len(s)
s += '\n    <!-- Title bar: light and flat, with dark writing -->\n'
s += S('ThemeOverlay.Bramble.Bar', '', {'colorControlNormal': '@color/bramble_bar_text', 'android:colorControlNormal': '@color/bramble_bar_text', 'actionMenuTextColor': '@color/bramble_bar_text', 'colorOnSurface': '@color/bramble_bar_text', 'colorOnSurfaceVariant': '@color/bramble_bar_text', 'colorPrimary': '@color/bramble_bar_text', 'colorSecondaryContainer': '#26FFFFFF', 'colorOnSecondaryContainer': '@color/bramble_bar_text',
       'android:textColorPrimary': '@color/bramble_bar_text', 'android:textColorSecondary': '@color/bramble_bar_dim', 'android:textColorHint': '@color/bramble_bar_dim'})
s += S('TextAppearance.Bramble.Title', 'TextAppearance.AppCompat.Widget.ActionBar.Title', {'android:textSize': '19sp', 'android:textColor': '@color/bramble_bar_text'})
s += S('TextAppearance.Bramble.Subtitle', 'TextAppearance.AppCompat.Widget.ActionBar.Subtitle', {'android:textSize': '13sp', 'android:textColor': '@color/bramble_bar_dim'})
s += S('Widget.Bramble.Toolbar', 'Widget.Material3.Toolbar', {'android:background': '@android:color/transparent', 'titleTextAppearance': '@style/TextAppearance.Bramble.Title', 'titleTextColor': '@color/bramble_bar_text', 'subtitleTextColor': '@color/bramble_bar_dim',
       'navigationIconTint': '@color/bramble_bar_text', 'titleCentered': 'false', 'materialThemeOverlay': '@style/ThemeOverlay.Bramble.Bar', 'popupTheme': '@style/ThemeOverlay.Bramble.Popup', 'android:minHeight': '@dimen/bramble_bar', 'contentInsetStart': '16dp', 'contentInsetStartWithNavigation': '56dp'})
s += '    <!-- Menus opened from the bar go back to dark writing on a light page -->\n'
for n, q in (('', ''), ('.Dark', 'dark_')):
    s += S('ThemeOverlay.Bramble.Popup' + n, '', {'colorControlNormal': f'@color/bramble_{q}text_dim', 'android:colorControlNormal': f'@color/bramble_{q}text_dim', 'colorOnSurface': f'@color/bramble_{q}text', 'colorOnSurfaceVariant': f'@color/bramble_{q}text_dim', 'colorSurfaceContainer': f'@color/bramble_{q}panel', 'colorPrimary': f'@color/bramble_{q}accent', 'android:textColorPrimary': f'@color/bramble_{q}text', 'android:textColorSecondary': f'@color/bramble_{q}text_dim'})
s += S('Widget.Bramble.Toolbar.Bar', 'Widget.Bramble.Toolbar', {'android:background': '@drawable/bramble_title_bar', 'android:theme': '@style/ThemeOverlay.Bramble.Bar'})
s += S('Widget.Bramble.ActionBar', 'Widget.Material3.ActionBar.Solid', {'background': '@drawable/bramble_title_bar', 'titleTextStyle': '@style/TextAppearance.Bramble.Title', 'subtitleTextStyle': '@style/TextAppearance.Bramble.Subtitle', 'elevation': '0dp'})
s += S('Widget.Bramble.AppBar', 'Widget.Material3.AppBarLayout', {'android:background': '@drawable/bramble_title_bar', 'liftOnScroll': 'false', 'elevation': '0dp'})
s += S('Widget.Bramble.CollapsingToolbar', 'Widget.Design.CollapsingToolbar', {'contentScrim': '@drawable/bramble_title_bar', 'expandedTitleTextAppearance': '@style/TextAppearance.Bramble.Title', 'collapsedTitleTextAppearance': '@style/TextAppearance.Bramble.Title',
       'expandedTitleTextColor': '@color/bramble_bar_text', 'collapsedTitleTextColor': '@color/bramble_bar_text'})
s += '\n    <!-- Tabs along the bottom: blue, with a blue line over it, for the one you\'re on -->\n'
s += S('TextAppearance.Bramble.Tab', 'TextAppearance.AppCompat.Caption', {'android:textSize': '12sp'})
s += S('Widget.Bramble.Tabs', 'Widget.Material3.BottomNavigationView', {'android:background': '@drawable/bramble_tab_bar', 'backgroundTint': '@null', 'android:minHeight': '@dimen/bramble_tabs', 'itemBackground': '@drawable/bramble_tab_on', 'itemActiveIndicatorStyle': '@null', 'itemIconTint': '@color/bramble_tab_item', 'itemTextColor': '@color/bramble_tab_item',
       'itemTextAppearanceActive': '@style/TextAppearance.Bramble.Tab', 'itemTextAppearanceInactive': '@style/TextAppearance.Bramble.Tab', 'itemTextAppearanceActiveBoldEnabled': 'false',
       'itemPaddingTop': '6dp', 'itemPaddingBottom': '6dp', 'activeIndicatorLabelPadding': '2dp', 'labelVisibilityMode': 'labeled', 'elevation': '0dp', 'itemRippleColor': '@null'})
s += S('Widget.Bramble.TopTabs', 'Widget.Material3.TabLayout', {'android:background': '@drawable/bramble_tab_bar', 'tabTextColor': '@color/bramble_bar_text', 'tabSelectedTextColor': '@color/bramble_blue', 'tabIconTint': '@color/bramble_tab_item',
       'tabIndicator': '@drawable/bramble_tab_line', 'tabIndicatorColor': '@color/bramble_blue', 'tabIndicatorFullWidth': 'true', 'tabIndicatorHeight': '3dp', 'tabRippleColor': '#400092CC'})
# The same bars again for screens that are always dark.
twin = s[bars:]; dark = ['ThemeOverlay.Bramble.Bar', 'TextAppearance.Bramble.Title', 'TextAppearance.Bramble.Subtitle'] + ['Widget.Bramble.' + x for x in ('Toolbar.Bar', 'Toolbar', 'ActionBar', 'AppBar', 'CollapsingToolbar', 'TopTabs', 'Tabs')]
twin = ''.join(x for x in re.findall(r'    <style .*?</style>\n', twin, re.S) if re.search(r'name="([^"]+)"', x)[1] in dark)
twin = re.sub('(' + '|'.join(re.escape(x) for x in dark) + r')(?=["<])', r'\1.Dark', twin).replace('bramble_bar_', 'bramble_dark_bar_').replace('ThemeOverlay.Bramble.Popup<', 'ThemeOverlay.Bramble.Popup.Dark<')
twin = re.sub(r'@(drawable/bramble_title_bar|drawable/bramble_tab_bar|color/bramble_tab_item)<', r'@\1_dark<', twin)
s += '\n    <!-- And the dark ones -->\n' + twin
s += '\n    <!-- Buttons -->\n'
s += S('Widget.Bramble.Fab', 'Widget.Material3.FloatingActionButton.Primary', {'shapeAppearance': '@style/ShapeAppearance.Bramble.Round', 'elevation': '2dp', 'backgroundTint': '?attr/colorPrimary', 'tint': '?attr/colorOnPrimary'})
s += S('Widget.Bramble.Fab.Wide', 'Widget.Material3.ExtendedFloatingActionButton.Primary', {'shapeAppearance': '@style/ShapeAppearance.Bramble.Round', 'elevation': '2dp', 'backgroundTint': '?attr/colorPrimary', 'android:textColor': '?attr/colorOnPrimary', 'iconTint': '?attr/colorOnPrimary'})
s += S('Widget.Bramble.Button', 'Widget.Material3.Button', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4'})
s += S('Widget.Bramble.Button.Text', 'Widget.Material3.Button.TextButton', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4'})
for n, b in (('Tonal', 'Widget.Material3.Button.TonalButton'), ('Outlined', 'Widget.Material3.Button.OutlinedButton')):
    s += S('Widget.Bramble.Button.' + n, b, {'shapeAppearance': '@style/ShapeAppearance.Bramble.4'})
s += '\n    <!-- Switches and sliders -->\n'
s += S('Widget.Bramble.Switch', 'Widget.Material3.CompoundButton.MaterialSwitch', {'track': '@drawable/bramble_switch_track', 'trackDecoration': '@null', 'android:thumb': '@drawable/bramble_switch_thumb', 'thumbTint': '@null', 'thumbIcon': '@null'})
s += S('Widget.Bramble.Switch.Old', 'Widget.AppCompat.CompoundButton.Switch', {'track': '@drawable/bramble_switch_track_old', 'trackTint': '@null', 'android:thumb': '@drawable/bramble_switch_thumb', 'thumbTint': '@null'})
s += S('Widget.Bramble.Slider', 'Widget.Material3.Slider.Legacy', {'trackHeight': '4dp', 'thumbWidth': '14dp', 'thumbHeight': '22dp', 'thumbColor': '?attr/colorPrimary'})
s += S('Widget.Bramble.PlainCard', 'CardView', {'cardCornerRadius': '2dp', 'cardElevation': '0dp', 'cardBackgroundColor': '?attr/colorSurfaceContainer'})
s += '\n    <!-- Cards, dialogs, sheets -->\n'
s += S('Widget.Bramble.Card', 'Widget.Material3.CardView.Filled', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4', 'cardBackgroundColor': '?attr/colorSurfaceContainer', 'cardElevation': '0dp'})
s += S('ThemeOverlay.Bramble.Dialog', 'ThemeOverlay.Material3.MaterialAlertDialog', {'shapeAppearanceCornerExtraLarge': '@style/ShapeAppearance.Bramble.4', 'dialogCornerRadius': '4dp', 'buttonBarPositiveButtonStyle': '@style/Widget.Bramble.Button.Text', 'buttonBarNegativeButtonStyle': '@style/Widget.Bramble.Button.Text', 'buttonBarNeutralButtonStyle': '@style/Widget.Bramble.Button.Text'})
s += S('ThemeOverlay.Bramble.Sheet', 'ThemeOverlay.Material3.BottomSheetDialog', {'bottomSheetStyle': '@style/Widget.Bramble.Sheet'})
s += S('Widget.Bramble.Sheet', 'Widget.Material3.BottomSheet.Modal', {'shapeAppearance': '@style/ShapeAppearance.Bramble.4', 'shapeAppearanceOverlay': '@style/ShapeAppearance.Bramble.4'})
w('values/widgets.xml', s + '</resources>\n')

ACT = {'actionBarStyle': '@style/Widget.Bramble.ActionBar', 'actionBarTheme': '@style/ThemeOverlay.Bramble.Bar', 'actionBarPopupTheme': '@style/ThemeOverlay.Bramble.Popup'}
TWINS = {'@style/' + x for x in dark}
t = '<resources>\n    <!-- An app picks the one built on the base theme it used before. -->\n'
for nm, base, q, extra in (('Theme.Bramble', 'Theme.Material3.DayNight.NoActionBar', '', M3), ('Theme.Bramble.Dark', 'Theme.Material3.Dark.NoActionBar', 'dark_', M3),
        ('Theme.Bramble.ActionBar', 'Theme.Material3.DayNight', '', {**M3, **ACT}), ('Theme.Bramble.Expressive.ActionBar', 'Theme.Material3Expressive.DayNight', '', {**M3, **ACT}),
        ('Theme.Bramble.Expressive', 'Theme.Material3Expressive.DayNight.NoActionBar', '', M3), ('Theme.Bramble.Expressive.Dark', 'Theme.Material3Expressive.Dark.NoActionBar', 'dark_', M3)):
    t += S(nm, base, {**palette3(q), **(extra if not q else {k: v + '.Dark' if v in TWINS else v for k, v in extra.items()}), **BARS})
w('values/themes.xml', t + '</resources>\n')
