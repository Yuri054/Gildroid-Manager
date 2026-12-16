# Spotify measurements used in Floe

All in dp at density 3.0 (device px / 3), taken from the user's screenshots and recordings.

## Player: About the artist card (2026-12-16)
- 16dp from the screen sides, 12dp corners, card #282828 on #121212.
- Picture 220dp tall, full card width; "About the artist" 16sp bold white, 16dp in.
- Under it: 19dp top padding; name 21sp bold (line 26sp) with a 16dp verified badge 6dp after;
  a grey line under it (Spotify: monthly listeners; Floe: albums on your server), 15sp.
- Follow: outlined pill 71x31dp, 14sp bold, 16dp from the right edge, centred on the two lines.
- Bio: 20dp below, grey 14sp on 18sp lines, three lines, the last ending "… see more" (bold white);
  16dp bottom padding.

## Home: Wrapped tab (2026-12-16)
- Wrapped chip: unselected, grey pill with a 1dp ring of violet #8A7CF0, green #9CC85A, gold
  #F2C14E, blue #86B4F5; selected, filled with drifting gold/violet/blue blobs on #A79CF5,
  dark bold text.
- Shortcut grid: 2 columns, 8dp gaps, tiles as Home's; tile art dark #181818 with a coloured rim.
- Big card: 204dp tall, 12dp corners, base #201E21; title lavender #9C9CF0 (wide face, centre
  63dp down), subtitle #A49CEC 15sp (centre 95dp), white "Let's go" pill 77x32dp, 23dp off the
  foot. Ripples of violet #6A4DF2, blue #5B7DF6, green #9CC85A, gold #F2E28C from top and foot;
  rim glows in the chip colours and turns. 24dp under the grid.
- Made for you cards 143dp square, 16dp apart, grey two-line captions.
- Top Songs page: note cards #282828, text #B4B4B4 14sp, 8dp corners; "N listens" in #F8988F
  bold; chips 32dp, selected white with black text.

## Home chips (2026-12-16)
- Choosing a chip scrolls the row so the chip before it starts the row (350ms).
- Pages fade through: out 150ms, in 250ms after 150ms.

## Earlier (see git history for detail)
- Mini player scrolling title: line ends 12dp before the buttons, 12dp fade.
- Premium bar (five tabs): 52dp tall, items 6.5dp from the top, labels at 14.5dp baseline,
  icons 26dp; Floe's mark 22dp in a 26dp box.
- Ticks: geometry in units of the circle radius r: start (-0.41r, 0.03r), joint (-0.19r,
  0.365r), end (0.43r, -0.27r), stroke 0.155r; row ticks 16dp.
- Player backdrop: stage s = min(s*1.2, 0.75), v = 0.44 + s*0.04; lyrics card s*1.75 (max 0.88),
  v-0.07 (min 0.3).
- Encore headers: most chromatic common swatch, HSL(h, min(s*2.6, 0.98), 0.28).
