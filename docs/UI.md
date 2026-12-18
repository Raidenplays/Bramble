# Bramble's look

![Every part, light and dark](ui-sheet.png)

Look here before drawing anything. The picture is made by `rom/source/vendor/bramble/kit/sheet.py` from the colours the apps use, so run that again after changing one. Sizes are dp.

| Part | What it is | Where it's drawn |
| --- | --- | --- |
| **Switch** | Square. Track 52 x 28, corners 4, `#0092CC` on, `#9A9A9A` off. Knob 20 x 20, corners 2, white, 4 in from the edge, nothing on it. 40% when it can't be used. | Apps: `kit/make.py`. Settings: patch `0155`. Settings' newer pages and Updates: patch `0148` (`Switch.kt`). Android's plain one, and Phone: patch `0156`. Bramble World: `compose/bramble/Controls.kt`, with its buttons. |
| **Title bar** | 40 to 52 tall, flat, `bar_top`, name in semibold 17 or 18, then a 2 line that runs from `#087099` to `#0092CC`. It never grows or shrinks. | `Ui.titleBar`, `kit`, patches `0106` and `0148` |
| **Row** | 54 tall in lists, 48 in settings, icon 12 in and 24 to 30 wide, a 1 pixel line under it from edge to edge. Name 16, second line 13. No cards, no gaps between groups. | patches `0107`, `0147`, `0157` and `0159` |
| **Heading** | One line, bold, 12, in the accent blue, with a line under it. Takes no room where it has no words. | patches `0157` and `0159` |
| **Tick** | A blue square, corners 2, with the tick in it. Never a circle. | patches `0158` and `0160` |
| **Button** | Corners 4. Main is blue with white writing, plain is `panel_high`, held is `#087099`. No shadow and no ripple. | `kit`, `HubView.button` |
| **Action bar** | 48 tall along the bottom. What you do most is in a 48 circle that stands 16 above it, with one action either side, and more at the end. | `ActionBar` in `Ui.kt` |
| **Dialog** | `panel`, corners 4, text buttons at the bottom right. | `kit` |
| **Side menu** | 232 wide, from the right, `#1E1E1E` in both modes. Delete sits by itself at the bottom. | `SideMenu` in `Ui.kt` |
| **Tick, choice, slider** | Tick box 20, corners 2. Slider line 4, handle 14 x 22, corners 2. | `kit` |
| **Hub row** | Yellow bubble or envelope or bell, green phone. Bold until it's read, then plain with a grey picture. | `HubRow`, `Kinds` |
| **Conversation** | Background `#CCE0E5` or `#12252B`. Theirs is white or grey, yours is pale or deep blue, corners 2. | `DetailPane`, BRM |
| **Symbols in Settings** | 24 square, lines 1.6 with square ends, and one solid piece in each. | patch `0154` |
| **Bedside clock** | `#7E2409` face, `#FF4F0A` hands, on black. | `Bedside.kt` |

Rules that hold everywhere:

- Corners are 4 or 2, or it's a full circle. Nothing in between.
- One blue. Red (`#D9261C`) is for something new or for deleting, green (`#779933`) is for calls.
- Every screen has a light and a dark version. `Ui.follow` in our own screens, `values-night` in the apps.
- Open Sans, and nothing lighter than regular below 18.
- A press is solid blue, not a ripple.

## Lock screen and codes

The lock screen's picture stays behind the PIN, pattern and password screens, 65% black over it. The title is Open Sans Light 23, the line under it 14 in `#D0D0D0`. The box is 220 by 44 with corners of 2: a thin white edge when empty, 2dp blue once there's something in it, red when it was wrong, and it shakes. Pattern dots are 10 across, white, with a ring of 15 and a 4dp line in blue, or red when wrong. Emergency call is bottom left and Number pad bottom right, 44 tall, with 18dp symbols. Knock Code's squares are up to 210 across, with 1dp lines at 60%, and dots for the taps above them. A tapped square goes `#087099` and fades in 0.3 seconds, with a blue ring.

Picture Password's picture is always 6 wide to 5 high. Numbers are white Open Sans with a dark shadow, 8 across, and go somewhere new after every drag. The one being dragged is marked only while choosing, never when unlocking. Two dots at the top say how many are done.

## Power menu and popups

The power menu is 90% black over everything, with one line in Open Sans Light 21 in the middle, and buttons along the bottom: a white symbol of 26 over a name of 12.5, up to six in a row. Popups have corners of 4, and buttons and chips in them 2.

A battery with its level inside is 26 by 12, with the number dark over the full part and white over the empty part. Outside, it's 12 high to the right with a % sign.
