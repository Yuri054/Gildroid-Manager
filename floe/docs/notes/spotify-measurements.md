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
- Big card (re-measured 2026-12-16 from the Wrapped tab): 204dp tall, 12dp corners, neutral base
  #1E1E1E under a fine grain. Title #A0A0F8, ultra-wide heavy face (cap ~13dp, ~277dp across),
  centre 66dp down; subtitle #A0A0E8 ~14sp, centre 95dp; "Let's go" 78x32dp, 24dp off the foot.
  Ripples are soft (blurred) arcs only near the middle, not edge to edge: a group above the title
  (rings centred ~52dp down, radii from ~22dp, ~17dp apart) and one below (centred ~108dp, radii
  from ~13dp). Each ring is violet at its ends (#5B42D0), then blue #6B7FE0, cyan #8FD3E8, and
  green #8DB52A / cream #F2E8A8 where it crosses the middle; they span ~±133dp at the foot.
  Rim ~2dp, glowing, turning: violet #3E3778, sky #88C8EC, teal, gold #E6B75D, cyan #A2DFE2,
  olive #577011.
- Shortcut tiles' art: near-black #141414 with grain, blurred wavy tongues of colour lapping in
  from the edges, an outlined icon in the middle (~46% of the tile): lavender #A0A0F0, coral
  #F09088, lime #C8E870. "Your Wrapped": small ripples above and below a slanted year banded
  gold/green/pale/blue. Top Songs: coral #F4A097 words on dark #212121 with red corner glows,
  cyan/green/blue wash from the foot behind a tall slanted dark (#262626) year.
- Made for you cards 143dp square, 16dp apart, grey two-line captions.
- Top Songs page: note cards #282828, text #B4B4B4 14sp, 8dp corners; "N listens" in #F8988F
  bold; chips 32dp, selected white with black text.

## Home chips (2026-12-16)
- The chips start at the picture's edge and fade out over 13dp there as they scroll under it;
  they run to the screen's right edge (12dp after the last chip at the end), no fade there.
- Choosing a chip scrolls the row so the chip before it starts the row (350ms).
- Pages fade through: out 150ms, in 250ms after 150ms.

## Home shelves (2026-12-16 recording)
- Covers 144dp square (cards 160dp with 8dp padding), 16dp apart, 16dp from the left edge.
- Headings 19.5sp bold ("Your playlists" 115dp across); 9dp from a heading's descenders to the
  covers; 58dp from a shelf's last text line to the next heading's cap top; 36dp from the last
  quick tile to the first heading.
- Card text: name 13sp bold, grey lines 13sp, 20sp line pitch; name's cap top 16dp under the
  cover. Jump back in labels each card ("Album", "Artist", "Playlist") in grey above the name.
- Quick tiles: 48dp tall, 8dp apart (56dp pitch), as Floe's already were. Chips 32dp tall.

## Earlier (see git history for detail)
- Mini player scrolling title: line ends 12dp before the buttons, 12dp fade.
- Premium bar (five tabs): 52dp tall, items 6.5dp from the top, labels at 14.5dp baseline,
  icons 26dp; Floe's mark 22dp in a 26dp box.
- Ticks: geometry in units of the circle radius r: start (-0.41r, 0.03r), joint (-0.19r,
  0.365r), end (0.43r, -0.27r), stroke 0.155r; row ticks 16dp.
- Player backdrop: stage s = min(s*1.2, 0.75), v = 0.44 + s*0.04; lyrics card s*1.75 (max 0.88),
  v-0.07 (min 0.3).
- Encore headers: most chromatic common swatch, HSL(h, min(s*2.6, 0.98), 0.28).

## Your Library: Library layout sheet (2026-12-16 recording)

- Sheet: "Library layout" centred and bold, divider under it. Cards 16dp from the sides,
  8dp corners, a shade lighter than the sheet. Card 1 (List, Grid) about 167dp tall, option
  centres about 116dp apart; card 2 (List, Grid, Compact) centres at about 87/169/261dp of
  360, dimmed to about 40% while "Pins section" is off.
- Each option: a phone outline (about 31x59dp) drawn in that layout, green when chosen, its
  name under it (green when chosen), and a radio button.
- "Pins section" / "Show your pinned items in a separate shelf" with a switch, between cards.
- With pins on: the sort row reads "Pins" (bold, layout button stays at the right); the
  pins in their layout; then a sort line "Recents" and the rest in the main layout. Grid is
  3 across; Compact 4 across, covers about 76dp, name and line under each.

## Mini player headphones (2026-12-16 screenshot)

- Spotify's glyph: 68x65 px (22.7x21.7dp), stroke about 6px (2dp). Band a full half circle
  (centre line radius 31px) whose ends run straight down about 1.3dp into flat-topped cups;
  cup sides lean in about 21° to a round foot, the cups about 20px across at the top.
  Floe's old glyph was 60x54 px with cups tilted 40°. In units of Floe's 24-unit icon at the
  mini player's size (3.21 px a unit): band radius 9.66 at y 11.55, cup tops y 12.8, cup
  width 4.3 across, sides 5.3 long, stroke 1.85; corners rounded 0.9, band and outer sides one line.
- Correction: the screenshots are 3 px a dp, so at the mini player's 24dp Spotify's glyph is
  22.7x21.7 units, centred at y 11.8; the drawing above is scaled 1.07 to that in a group.
- Full player's device row: Spotify's headphones are smaller, 58x53 px (19.3x17.7dp), centre
  at x 92.5 px, y 1988 px (Floe's old: 61x57 at 91, 1992). Floe draws them at 20.5dp there,
  padded so the centre and the device name stay put.
