"""Work, tools and everything tidy."""
from pen import *
import math

@icon('slate', 'com.google.android.gm')
def gmail():  # a letter with a berry seal
    R(5, 14, 62, 44, 4, CREAM, s=1); P('M6,56 L28,36 L44,36 L66,56 C65,57.500 64,58 62,58 L10,58 C8,58 7,57.500 6,56Z', '#E2CB98'); P('M6,16 C7,14.500 8,14 10,14 L62,14 C64,14 65,14.500 66,16 L40,39 C38,41 34,41 32,39Z', ('#FFFDF6', '#EEDCB2'), s=1); O(36, 38, 9.500, ('#E2695C', '#9C2228'), s=1); leaf(32.500, 43, 13, 48)

@icon('sky', 'com.android.chrome', 'com.chrome.beta', 'com.brave.browser', 'com.microsoft.emmx', 'com.duckduckgo.mobile.android', 'com.opera.browser')
def chrome():  # a window to the web
    R(5, 10, 62, 52, 5, WHITE, s=1); P('M5,24 L5,15 C5,12 7,10 10,10 L62,10 C65,10 67,12 67,15 L67,24Z', ('#5C7282', '#33424E')); P('M10,24 L12,16 C12.500,14 13.500,14 15,14 L29,14 C31,14 31.500,14.500 32,16 L34,24Z', '#FFFFFF'); leaf(15, 21, 6, 45); L('M22,19 L28,19', '#8796A3', 1.600); O(61, 17, 2, APPLE); O(55, 17, 2, '#F0BF56'); O(49, 17, 2, LIGHT); R(11, 27, 50, 7, 3.500, '#DDE5EB'); O(15, 30.500, 1.600, LEAF); P('M11,56 L24,40 L33,50 L41,43 L61,56Z', LEAF); P('M33,50 L41,43 L61,56 L38,56Z', STEM); berry(51, 42, 4, '#F0BF56')

@icon('purple', 'org.mozilla.firefox', 'org.mozilla.fenix', 'org.mozilla.focus')
def firefox():  # a telescope
    for x, y, r in ((58, 8, 1.600), (66, 22, 1.200), (44, 5, 1.200), (12, 10, 1.300), (8, 30, 1)): O(x, y, r, '#FFFFFF')
    L('M34,42 L18,68 M36,42 L38,69 M38,42 L54,67', '#54331A', 3.600, s=1); rot(-28, 36, 34); R(0, 28, 18, 13, 2, ('#B97A3C', '#6B3E17'), s=1); R(16, 25, 24, 19, 2, GOLD, s=1); R(38, 22, 26, 25, 2.500, ('#E0A04E', '#9C5A1E'), s=1); R(60, 20.500, 7, 28, 2.500, GOLD, s=1); rot(); berry(36, 42, 4.500); leaf(20, 24, 13, 100)

@icon('orange', 'com.google.android.apps.photos', 'com.google.android.apps.photosgo')
def photos():  # a photo album
    P('M4,14 L36,18 L68,14 L68,58 L36,62 L4,58Z', ('#8F73DE', '#4C3296'), s=1); P('M7,15 L36,19 L36,59 L7,55.500Z', CREAM); P('M65,15 L36,19 L36,59 L65,55.500Z', ('#FFFFFF', '#E9DDBF')); rot(6, 21, 36); R(11, 22, 20, 14, 0, '#FFFFFF', s=1); R(12.500, 23.500, 17, 11, 0, '#74BBE8'); P('M12.500,34.500 L19,27 L24,32 L26,30 L29.500,34.500Z', STEM); R(13, 41, 17, 12, 0, '#FFFFFF', s=1); R(14.500, 42.500, 14, 9, 0, '#F7B55A'); O(21.500, 48, 2.600, '#FFF6DF'); rot(-6, 51, 36); R(41, 23, 20, 27, 0, '#FFFFFF', s=1); R(43, 25, 16, 19, 0, '#CDEBDB'); rot(); leaf(47, 41, 15, 60); L('M36,19 L36,60', '#8A7752', 1.400, .7)

@icon('slate', 'com.google.android.apps.docs')
def drive():  # a filing cabinet
    P('M20,14 L26,4 L52,4 L52,14Z', CREAM); P('M24,14 L30,7 L56,7 L56,14Z', '#74BBE8'); R(12, 12, 48, 52, 3, ('#57B17E', '#2A6B4A'), s=1)
    for y in (16, 32, 48): R(16, y, 40, 13, 1.500, ('#8CCFA0', '#4B9C70'), s=1); R(29, y + 7.500, 14, 2.800, 1.400, '#FFF6DF'); R(31, y + 2, 10, 4, .6, '#FFFFFF')
    leaf(50, 8, 13, 50); berry(21, 54.500, 2.800)

@icon('blue', 'com.google.android.apps.docs.editors.docs', 'com.microsoft.office.word')
def docs():  # a page and a pen
    R(10, 6, 44, 58, 3, WHITE, s=1); P('M42,6 L54,18 L45,18 C43,18 42,17 42,15Z', '#B9C9DA'); L('M17,24 L47,24 M17,31 L47,31 M17,38 L41,38 M17,45 L36,45 M17,15 L33,15', '#8FA3B5', 2.200); L('M17,15 L33,15', BERRY, 3); rot(38, 52, 46); R(48, 18, 9, 38, 1.500, ('#4A5763', '#12181E'), s=1); R(48, 18, 9, 6, 1.500, GOLD); P('M48,56 L57,56 L52.500,67Z', GOLD); L('M52.500,60 L52.500,66', INK, 1); rot(); leaf(14, 60, 14, 35)

@icon('green', 'com.google.android.apps.docs.editors.sheets', 'com.microsoft.office.excel')
def sheets():  # an abacus
    R(6, 8, 60, 56, 4, WOOD, s=1); R(11, 13, 50, 46, 1, '#1F5C40')
    rows = ((20, (16, 23, 30, 54), APPLE), (29, (16, 40, 47, 54), '#F0BF56'), (38.500, (16, 23, 47, 54), BERRY), (48, (16, 23, 30, 37, 54), '#35B4E6'), )
    for y, xs, c in rows:
        L(f'M11,{y} L61,{y}', STEEL[1], 1.800, cap='butt')
        for x in xs: berry(x + 1, y, 3.700, c)
    L('M14,55 L58,55', '#FFFFFF', 1.200, .25); leaf(54, 12, 13, 40)

@icon('yellow', 'com.google.android.apps.docs.editors.slides', 'com.microsoft.office.powerpoint')
def slides():  # a chart on an easel
    L('M24,48 L14,68 M48,48 L58,68 M36,48 L36,66', '#54331A', 3.400, s=1); R(6, 9, 60, 42, 2, WHITE, s=1); R(4, 6, 64, 6, 2, ('#8A5522', '#54331A'), s=1); R(14, 33, 8, 12, 1, ROSE); R(25, 26, 8, 19, 1, BERRY); R(36, 30, 8, 15, 1, '#35B4E6'); R(47, 19, 8, 26, 1, LEAF); L('M12,45.500 L58,45.500', '#8796A3', 1.600); leaf(51, 19, 10, 50)

@icon('blue', 'com.google.android.calendar')
def gcalendar():  # a desk planner
    P('M10,20 L62,20 L68,62 L4,62Z', ('#8A5522', '#54331A'), s=1); P('M12,14 L60,14 L64,58 L8,58Z', WHITE, s=1); P('M12,14 L60,14 L61,25 L11,25Z', BERRY); L('M19,19.500 L34,19.500', '#FFFFFF', 2.400)
    for x in (18, 27, 36, 45, 54): L(f'M{x},10 L{x},17', '#B9C4CC', 2.600)
    for r, y in enumerate((31, 40, 49)):
        for i in range(5): x = 36 + (i - 2) * (10 + r * .5); O(x, y, 2.400, '#CBD4DC')
    berry(26, 31, 3.600, APPLE); berry(46.500, 40, 3.600, LEAF); berry(36, 49, 3.600); leaf(57, 52, 12, 50)

@icon('yellow', 'com.google.android.keep')
def keep():  # a note pinned up
    rot(5); R(12, 16, 46, 46, 1, '#E9A23B', s=1); rot(-4); P('M12,12 L60,12 L60,48 L48,60 L12,60Z', ('#FFF3B8', '#FFE07A'), s=1); P('M60,48 L48,48 L48,60Z', '#D9A638'); L('M19,28 L22,31 L27,25 M19,40 L22,43 L27,37', LEAF, 2.800); L('M32,29 L51,29 M32,41 L45,41 M19,52 L38,52', '#B9892B', 2.400); rot(); L('M36,12 L36,18', INK, 1.400); berry(36, 10, 5.600, APPLE, 1); leaf(38, 7, 11, 35)

@icon('teal', 'com.google.android.apps.translate')
def translate():  # a phrase book, speaking up
    P('M8,36 L36,42 L64,36 L64,62 L36,67 L8,62Z', ('#8A4B1A', '#54290C'), s=1); P('M36,41 C28,34 18,33 11,35 L11,59 C20,57 29,58 36,64Z', CREAM); P('M36,41 C44,34 54,33 61,35 L61,59 C52,57 43,58 36,64Z', ('#FFFFFF', '#E9DDBF')); L('M16,42 C21,41 27,42 31,45 M16,49 C21,48 27,49 31,52 M56,42 C51,41 45,42 41,45 M56,49 C51,48 45,49 41,52', '#C0A673', 1.800)
    P('M10,5 L30,5 C33,5 35,7 35,10 L35,19 C35,22 33,24 30,24 L22,24 L15,31 L16,24 L10,24 C7,24 5,22 5,19 L5,10 C5,7 7,5 10,5Z', ('#E2695C', '#A52A2C'), s=1); P('M42,9 L62,9 C65,9 67,11 67,14 L67,22 C67,25 65,27 62,27 L58,27 L59,33 L52,27 L42,27 C39,27 37,25 37,22 L37,14 C37,11 39,9 42,9Z', ('#8F73DE', '#4C3296'), s=1); L('M12,14.500 L28,14.500', '#FFFFFF', 2.600); L('M44,15 C47,12 49,18 52,15 C55,12 57,18 60,15 M46,21 C49,18 51,24 54,21', '#FFFFFF', 2.200)

@icon('lime', 'com.google.android.googlequicksearchbox')
def google():  # a magnifying glass over a leaf
    leaf(8, 60, 46, 48); L('M8,60 L4,66', STEM, 3); L('M50,50 L65,65', ('#8A5522', '#54331A'), 8, s=1); ring(34, 32, 21, STEEL, 5, s=1); O(34, 32, 18.500, '#DFF3FB', .5); leaf(20, 47, 34, 50); L('M20,47 L42,21 M27,39 L27,31 M27,39 L36,38 M34,31 L34,24 M34,31 L42,30', STEM, 1.600); L('M21,26 C23,20 27,17 32,16', '#FFFFFF', 3, .85)

@icon('navy', 'com.google.android.apps.authenticator2', 'com.azure.authenticator', 'com.beemdevelopment.aegis')
def authenticator():  # a lock with a clock in it
    L('M20,34 L20,22 C20,2 52,2 52,22 L52,34', STEEL, 7, s=1); R(8, 29, 56, 36, 7, GOLD, s=1); O(36, 47, 14, '#FFF6DF', s=1); P('M36,47 L36,35 C43,35 48,40 48,47 C48,53 43,59 36,59Z', LEAF); L('M36,47 L36,38 M36,47 L43,51', INK, 2.600); berry(36, 47, 2.800); O(14.500, 35.500, 1.600, '#A5681C'); O(57.500, 35.500, 1.600, '#A5681C'); O(14.500, 58.500, 1.600, '#A5681C'); O(57.500, 58.500, 1.600, '#A5681C')

@icon('navy', 'com.google.android.apps.chromecast.app', 'com.amazon.dee.app')
def google_home():  # a house with the lights on
    O(57, 12, 5, '#FFF1CC'); P('M0,72 C10,58 62,58 72,72Z', ('#57B17E', '#2F7A53')); R(48, 14, 8, 16, 1, '#8A3A2E'); P('M14,32 L58,32 L58,64 L14,64Z', CREAM, s=1); P('M36,8 L66,34 L60,39 L36,18 L12,39 L6,34Z', ('#E2695C', '#A52A2C'), s=1); R(20, 39, 12, 12, 1, '#FFD05A'); L('M26,39 L26,51 M20,45 L32,45', '#8A5522', 1.600); P('M39,64 L39,46 C39,39 51,39 51,46 L51,64Z', BERRY); O(48, 54, 1.400, '#FFE27A'); O(36, 28, 3.600, '#FFD05A'); leaf(17, 64, 13, 80); leaf(56, 64, 12, 60)

@icon('blue', 'com.google.android.apps.bard')
def gemini():  # a little robot
    L('M36,16 L36,9', STEM, 2.600); leaf(36, 11, 13, 40); leaf(36, 11, 13, 140); R(4, 30, 8, 16, 3, STEEL); R(60, 30, 8, 16, 3, STEEL); R(10, 16, 52, 42, 11, WHITE, s=1); R(15, 22, 42, 27, 9, '#22303B'); berry(27, 34, 5.500, '#35B4E6'); berry(45, 34, 5.500, '#35B4E6'); L('M31,43 C33,45.500 39,45.500 41,43', LIGHT, 2.200); R(26, 58, 20, 8, 2, STEEL, s=1); O(18, 54, 1.400, APPLE); O(23, 54, 1.400, '#F0BF56')

@icon('slate', 'com.openai.chatgpt')
def chatgpt():  # a typewriter
    R(19, 3, 34, 30, 1, WHITE, s=1); L('M25,11 L47,11 M25,17 L42,17', '#8796A3', 2); leaf(42, 27, 11, 50); R(10, 24, 52, 9, 4.500, ('#4A5763', '#12181E'), s=1); O(8, 28.500, 4, APPLE); O(64, 28.500, 4, APPLE); P('M14,32 L58,32 L60,44 L67,60 C67,63 66,65 63,65 L9,65 C6,65 5,63 5,60 L12,44Z', ('#57B59F', '#1E6656'), s=1); R(20, 36, 32, 5, 2.500, '#12332C')
    for y, n, d in ((48, 7, 6.600), (54, 8, 6.600), (60, 5, 6.600)):
        for i in range(n): O(36 + (i - (n - 1) / 2) * d, y, 2.200, '#FFF6DF' if not (y == 54 and i == 5) else BERRY)

@icon('brown', 'com.anthropic.claude')
def claude():  # a quill and an ink pot
    R(6, 36, 44, 28, 1, CREAM, s=1); L('M11,43 C15,40 17,46 21,43 C25,40 27,46 31,43 M11,50 C15,47 17,53 21,50 M11,57 L24,57', '#4A230B', 1.800); R(33, 40, 28, 25, 5, ('#4C6A9A', '#141F3E'), s=1); R(39, 34, 16, 7, 2, ('#5F80B4', '#22345C'), s=1); E(47, 35, 6, 1.800, '#0B1226'); P('M47,36 C44,20 50,6 68,2 C68,18 62,30 47,36Z', WHITE, s=1); P('M47,36 C52,24 58,13 68,2 C68,18 62,30 47,36Z', '#C9D4DE'); L('M47,37 C51,25 57,14 66,4', '#8796A3', 1.400); leaf(40, 60, 13, 45)

@icon('sky', 'com.microsoft.office.outlook')
def outlook():  # the mailbox at the end of the drive
    P('M-2,72 C14,60 56,60 74,72Z', ('#7BC18F', '#2F7A53')); R(32, 44, 8, 26, 0, WOOD, s=1); P('M8,46 L8,28 C8,12 30,12 30,28 L30,46Z', '#12304E', s=1); P('M19,16 L54,16 C64,16 66,24 66,30 L66,46 L30,46 L30,28 C30,20 25,16 19,16Z', ('#5F9BE0', '#1F4F96'), s=1); P('M2,30 L24,30 L24,43 L2,43Z', WHITE, s=1); L('M3,31 L13,38 L23,31', '#8FA3B5', 1.600); R(48, 6, 4, 22, 1, APPLE); R(48, 6, 14, 8, 1, APPLE); leaf(54, 41, 13, 50); leaf(40, 64, 13, 45)

@icon('coral', 'com.microsoft.office.officehubrow')
def office():  # the pot of pens
    rot(-10, 26, 40); R(20, 8, 8, 40, 1, GOLD, s=1); P('M20,8 L28,8 L24,0Z', '#F2D5A8'); P('M22.600,3 L25.400,3 L24,0Z', INK); rot(4, 38, 40); R(33, 4, 8, 44, 2, ('#8F73DE', '#4C3296'), s=1); R(33, 4, 8, 7, 2, '#FFFFFF'); rot(14, 48, 40); R(46, 12, 8, 36, 1, ('#57B17E', '#2F7A53'), s=1); R(46, 8, 8, 6, 2, ROSE); rot(); P('M14,32 L58,32 L55,62 C55,65 53,66 51,66 L21,66 C19,66 17,65 17,62Z', STEEL, s=1); E(36, 32, 22, 3.600, '#FFFFFF'); R(23, 42, 26, 14, 2, '#FFF6DF'); leaf(30, 53, 14, 35)

@icon('sky', 'com.microsoft.skydrive')
def onedrive():  # a balloon carrying papers up
    P('M0,62 C0,56 6,54 10,56 C13,50 23,51 25,57 C30,56 34,59 33,64 L0,64Z M44,16 C44,12 48,11 51,12 M50,56 C50,52 54,51 57,52 C59,48 66,48 68,53 C72,52 75,55 74,59 L50,59Z', '#FFFFFF', .75); L('M24,38 L30,54 M48,38 L42,54', '#54331A', 1.600); P('M36,3 C54,3 60,18 55,29 C52,36 46,40 44,44 L28,44 C26,40 20,36 17,29 C12,18 18,3 36,3Z', ('#FFFFFF', '#D3DAE2'), s=1); P('M36,3 C28,10 26,32 32,44 L28,44 C26,40 20,36 17,29 C12,18 18,3 36,3Z', ('#5F9BE0', '#2A62AE')); P('M36,3 C44,10 46,32 40,44 L44,44 C46,40 52,36 55,29 C60,18 54,3 36,3Z', ('#5F9BE0', '#2A62AE')); R(31, 49, 10, 8, 0, '#FFF6DF'); R(28, 54, 16, 12, 2.500, WOOD, s=1); L('M29,58 L43,58 M29,62 L43,62', '#7A4316', 1.200); leaf(36, 30, 13, 70)

@icon('blue', 'com.dropbox.android')
def dropbox():  # a treasure chest
    P('M10,30 L12,14 C13,9 16,8 20,8 L52,8 C56,8 59,9 60,14 L62,30Z', ('#B9691F', '#6B3511'), s=1); P('M14,30 L16,16 C16.500,13 18,12 21,12 L51,12 C54,12 55.500,13 56,16 L58,30Z', '#3A1C08')
    for x, y, r, c in ((20, 31, 6, '#F0BF56'), (31, 28, 7, BERRY), (43, 28, 6.500, APPLE), (53, 31, 5.500, '#35B4E6'), (37, 33, 5, '#F0BF56')): berry(x, y, r, c)
    leaf(33, 23, 11, 60); R(7, 34, 58, 30, 3, ('#D08A3E', '#8A4B1A'), s=1); L('M8,44 L64,44 M8,54 L64,54', '#6B3511', 1.200, .6); R(13, 34, 6, 30, 0, GOLD); R(53, 34, 6, 30, 0, GOLD); R(29, 34, 14, 15, 2, GOLD, s=1); O(36, 40, 2.400, '#54290C'); P('M34.800,40 L37.200,40 L38,45.500 L34,45.500Z', '#54290C')

@icon('slate', 'notion.id', 'md.obsidian')
def notion():  # a ring binder
    R(10, 6, 52, 60, 4, ('#E2695C', '#8A1F22'), s=1); R(14, 6, 6, 60, 0, '#000000', .18); R(24, 10, 34, 52, 1.500, WHITE, s=1); R(60, 14, 7, 9, 1.500, '#F0BF56'); R(60, 26, 7, 9, 1.500, LEAF); R(60, 38, 7, 9, 1.500, '#35B4E6'); L('M31,20 L51,20 M31,28 L51,28 M31,36 L46,36', '#8796A3', 2.200); leaf(34, 56, 18, 42)
    for y in (18, 36, 54): L(f'M18,{y} C20,{y-5} 25,{y-5} 27,{y}', STEEL, 2.800); O(27, y + .5, 1.600, '#4A5763')

@icon('navy', 'com.x8bit.bitwarden', 'com.lastpass.lpandroid', 'com.agilebits.onepassword', 'com.onepassword.android')
def bitwarden():  # a safe
    R(12, 60, 9, 7, 1, '#12181E'); R(51, 60, 9, 7, 1, '#12181E'); R(6, 8, 60, 54, 5, STEEL, s=1); R(12, 14, 48, 42, 3, ('#B9C6D0', '#6F808E'), s=1); R(7.500, 20, 4, 8, 1, '#4A5763'); R(7.500, 42, 4, 8, 1, '#4A5763'); O(34, 35, 14, '#F4F7F9', s=1)
    for a in range(0, 360, 30): c, d = math.cos(math.radians(a)), math.sin(math.radians(a)); L(f'M{34+10.500*c:.2f},{35+10.500*d:.2f} L{34+12.500*c:.2f},{35+12.500*d:.2f}', '#4A5763', 1.300)
    O(34, 35, 7, ('#4A5763', '#12181E')); leaf(31, 38, 8.500, 50); L('M54,28 L54,42', '#FFFFFF', 4, s=1); berry(54, 28, 3); berry(54, 42, 3)

@icon('purple', 'ch.protonmail.android')
def proton_mail():  # a letter behind a shield
    rot(-8); R(4, 10, 52, 36, 3, WHITE, s=1); L('M6,13 L30,32 L54,13', '#A9B6C4', 2.400); rot(); P('M46,24 C52,28 60,29 66,29 C67,46 61,60 46,67 C31,60 25,46 26,29 C32,29 40,28 46,24Z', GOLD, s=1); P('M46,30 C51,33 56,34 61,34 C61,47 56,56 46,61.500 C36,56 31,47 31,34 C36,34 41,33 46,30Z', ('#57B17E', '#2A6B4A')); leaf(40, 53, 19, 52, '#CDEBDB', '#8ADBA9')

@icon('indigo', 'ch.protonvpn.android', 'com.nordvpn.android', 'net.mullvad.mullvadvpn', 'com.expressvpn.vpn', 'com.wireguard.android')
def vpn():  # a tunnel
    P('M0,72 L0,34 C4,8 22,4 36,4 C50,4 68,8 72,34 L72,72Z', ('#7BC18F', '#2F7A53'), s=1); P('M8,72 L8,40 C8,20 20,12 36,12 C52,12 64,20 64,40 L64,72Z', ('#C9D1D8', '#7F8D99')); P('M15,72 L15,42 C15,26 24,19 36,19 C48,19 57,26 57,42 L57,72Z', ('#0C1030', '#22284F')); P('M31,44 L41,44 L54,72 L18,72Z', '#4A5763'); L('M36,47 L36,50 M36,55 L36,59 M36,64 L36,70', '#FFE27A', 2.400); P('M31,44 C31,36 41,36 41,44Z', '#FFE9A8'); L('M36,12 L36,19 M20,17 L24,23 M52,17 L48,23 M10,30 L16,33 M62,30 L56,33', '#6F7D89', 1.800); leaf(40, 10, 15, 30); leaf(12, 16, 13, 130)

@icon('black', 'com.termux')
def termux():  # an old computer
    R(8, 4, 56, 46, 6, ('#F2E6C8', '#C7B68C'), s=1); R(14, 10, 44, 33, 5, '#12251C'); L('M20,18 L25,22 L20,26', LIGHT, 2.800); L('M29,26 L38,26', LIGHT, 2.800); L('M20,33 L34,33', LEAF, 2, .7); leaf(44, 37, 11, 50); O(57, 46.500, 1.400, APPLE); P('M12,54 L60,54 L67,66 L5,66Z', ('#E9DAB2', '#B5A278'), s=1); L('M16,58 L56,58 M14,62 L58,62', '#7C6C47', 2)

@icon('slate', 'com.github.android')
def github():  # branches with berries on them
    L('M22,64 L22,8', ('#8A5522', '#54331A'), 4.400, s=1); L('M22,50 C22,40 46,44 46,30 L46,14', LEAF, 3.600, s=1); L('M45.500,33 C47,27 60,31 60,22', LEAF, 3); leaf(22, 34, 14, 150); leaf(46, 24, 11, 150); leaf(22, 58, 12, 20); berry(22, 10, 6.500, BERRY, 1); berry(46, 13, 6, ROSE, 1); berry(60, 21, 4.800, '#F0BF56', 1); berry(22, 49, 6, BERRY, 1); berry(22, 64, 5, '#8F73DE', 1)

@icon('teal', 'io.homeassistant.companion.android')
def home_assistant():  # a light bulb growing on a stem
    O(36, 28, 27, '#FFE9A8', .28); L('M36,72 C34,66 38,64 36,58', STEM, 3.600); P('M36,6 C50,6 57,16 57,26 C57,36 48,40 46,48 L26,48 C24,40 15,36 15,26 C15,16 22,6 36,6Z', ('#FFF3B8', '#F3B53A'), s=1); L('M31,47 L29,31 L33,34 L36,29 L39,34 L43,31 L41,47', '#B9691F', 1.800); R(26, 47, 20, 5, 1.500, STEEL, s=1); R(27.500, 52, 17, 4.500, 1.500, '#A9B6C0'); R(30, 56, 12, 4, 1.500, '#6F7D89'); L('M22,22 C23,16 27,13 31,12', '#FFFFFF', 3, .9); leaf(36, 67, 15, 30); leaf(35.500, 68, 14, 150)

@icon('slate', 'com.tailscale.ipn')
def tailscale():  # links in a chain
    rot(-38)
    for x, c in ((2, STEEL), (48, STEEL)): L(box(x, 26, 24, 20, 9), c, 6, s=1)
    L(box(23, 26, 28, 20, 9), ('#8F73DE', '#4C3296'), 6.500, s=1); L('M19,28 C24,30 26,32 26,36', STEEL[0], 6, cap='butt'); L('M55,44 C50,43 48,40 48,36', STEEL[1], 6, cap='butt'); rot(); leaf(37, 30, 15, 70); berry(36, 33, 3.600, ROSE)

@icon('red', 'com.adobe.reader')
def adobe_reader():  # a scroll
    P('M16,12 L56,12 L56,60 L16,60Z', CREAM, s=1); L('M24,22 L48,22 M24,29 L48,29 M24,36 L48,36 M24,43 L38,43', '#B99A63', 2.200); R(8, 6, 56, 10, 5, ('#FFF9EA', '#CDB277'), s=1); R(8, 56, 56, 10, 5, ('#FFF9EA', '#CDB277'), s=1); R(4, 8, 6, 6, 2, '#8A5522'); R(62, 8, 6, 6, 2, '#8A5522'); R(4, 58, 6, 6, 2, '#8A5522'); R(62, 58, 6, 6, 2, '#8A5522'); P('M42,50 L40,62 L45,58 L50,62 L48,50Z', '#7C1B1E'); O(45, 47, 6.500, ('#E2695C', '#9C2228'), s=1); leaf(42.600, 50.500, 8.500, 50)

@icon('purple', 'com.canva.editor')
def canva():  # a painter's palette
    P('M34,10 C54,8 68,20 67,36 C66,46 56,44 50,45 C44,46 48,54 46,58 C43,65 30,64 22,59 C10,52 4,42 6,32 C8,18 20,11 34,10Z', ('#EDBE84', '#B9753A'), s=1)
    for x, y, r, c in ((22, 25, 5.500, APPLE), (37, 19, 5.500, '#F0BF56'), (52, 26, 5.500, LEAF), (16, 39, 5, '#35B4E6'), (25, 51, 5, BERRY)): berry(x, y, r, c)
    E(37, 53, 4.600, 3.800, '#4A2C78'); rot(40, 46, 40); R(44, 2, 4.500, 34, 2, ('#4A5763', '#12181E'), s=1); R(43, 34, 6.500, 8, 1, STEEL); P('M43,42 L49.500,42 C50.500,48 48,52 46.200,56 C44.500,52 42,48 43,42Z', ROSE); rot()

@icon('black', 'com.lemon.lvoverseas')
def capcut():  # scissors on a strip of film
    rot(-12, 36, 22); R(-6, 8, 84, 25, 0, '#12181E', s=1)
    for i in range(10): R(-2 + i * 8, 10, 4, 3, .6, '#8796A3'); R(-2 + i * 8, 28, 4, 3, .6, '#8796A3')
    for x, c in ((-2, '#74BBE8'), (19, '#F7B55A'), (40, '#CDEBDB'), (61, '#F3A6C4')): R(x, 15, 19, 11, 1, c)
    rot(); P('M26,4 C30,16 38,32 42,44 L37,46 C32,32 26,18 26,4Z', STEEL, s=1); P('M48,5 C44,16 36,30 30,42 L35,45 C42,32 48,18 48,5Z', ('#F4F7F9', '#A9B6C0'), s=1); O(36.500, 33, 2, '#33424E'); ring(26, 53, 8, ('#8F73DE', '#4C3296'), 5, s=1); ring(46, 54, 8, ('#8F73DE', '#4C3296'), 5, s=1); leaf(52, 46, 12, 40)

@icon('purple', 'com.topjohnwu.magisk')
def magisk():  # a bramble with its roots showing, and a little magic at the tips
    P('M-2,33 C12,29 24,34 36,31 C50,28 60,33 74,30 L74,74 L-2,74Z', ('#5A3A22', '#24140C')); L('M-2,33 C12,29 24,34 36,31 C50,28 60,33 74,30', '#8ADBA9', 3)
    for x, y, r in ((9, 44, 2.200), (63, 41, 2.600), (60, 65, 2), (14, 66, 1.600)): O(x, y, r, '#8A6242', .8)
    L('M36,37 C35,44 37,52 35,64 M36,38 C29,42 22,43 17,54 M36,38 C44,42 50,43 55,54 M25.500,45 C24,50 26,54 25,62 M46.500,45 C48,50 46,54 48,62', '#FFE7B8', 3.400, s=1); L('M36,36.500 C35,44 37,50 35.500,58', '#FFF6DF', 5.200)
    for x, y in ((35, 64), (17, 54), (55, 54), (25, 62), (48, 62)): O(x, y, 5, '#C9A6FF', .35); O(x, y, 2.500, '#F3E8FF')
    L('M36,34 C36,26 35,22 36,14', STEM, 4); leaf(36, 25, 22, 150); leaf(36, 25, 22, 30); berry(30, 13, 5); berry(42, 13, 5); berry(36, 7, 5.200, ROSE); berry(36, 15, 5)
    for x, y, s in ((11, 12, 4.500), (61, 13, 3.600)): P(f'M{x},{y-s} L{x+s*.28},{y-s*.28} L{x+s},{y} L{x+s*.28},{y+s*.28} L{x},{y+s} L{x-s*.28},{y+s*.28} L{x-s},{y} L{x-s*.28},{y-s*.28}Z', '#FFFFFF', .9)
