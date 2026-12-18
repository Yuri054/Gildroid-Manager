# Session server for Floe Monochrome

Floe Monochrome can reach Monochrome in two ways (Settings › Developer options › Monochrome
access):

- **Website check**: the same Cloudflare check Monochrome's web player uses. Nothing to set up.
- **API key**: Monochrome's [official API](https://docs.monochrome.st). This is steadier: there's
  no check, links come with a source Monochrome picks, and a failed source is swapped for
  another.

Monochrome's [usage policy](https://docs.monochrome.st/#description/usage-policy) says an API
key is for your own use and must not be put in an app. Instead, keep the key on your own server
and exchange it there for a session, which is all the app gets. `monochrome_session_server.py`
does that exchange, using only Python's standard library.

## Run it

```sh
export MONOCHROME_API_KEY='mk.…'          # your key: never commit or share it
export FLOE_PASSWORD='a long random password'
python3 monochrome_session_server.py     # listens on 127.0.0.1:8787
```

`BIND` and `PORT` change where it listens. To reach it from the phone away from home, put it
behind HTTPS, with a reverse proxy (Caddy, nginx) on the server that already runs your
Navidrome, or with a tunnel. Don't expose plain HTTP to the internet.

In Floe, choose **API key** under Monochrome access, then set **Session server** to the
address (for example `https://music.example.com/monochrome/session`) and the password, and tap
**Test**.

## What it does

Floe sends `POST /session` with `Authorization: Bearer <password>`. The server answers with
Monochrome's own `{"session": "...", "expires": <unix seconds>}`. One session is kept and
handed out until half an hour before it runs out. Sessions last up to 12 hours, so Monochrome
is asked about twice a day. If Monochrome answers 429, the server passes on its `Retry-After`
and won't ask again before then. It never logs the key or a session.

## Being a good client

Floe follows the API's rules. It waits out a 429 for as long as `Retry-After` says. It reports
how each stream went (`/v2/report`). It asks for another source with `failed=` only after one
fails, giving up after three tries. It asks for a stream link only when a song starts. It
never crawls or mirrors the catalog. Downloads are songs you pick, one at a time.
