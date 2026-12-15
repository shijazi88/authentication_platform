# Yemen Demo Bank — Yemen ID demo

A small "internet banking" site that plays a Yemen ID service provider, so a presenter can run the
whole cycle in a browser while a phone with the Yemen ID app plays the customer:

1. **Open an account** — consent request → the customer approves with a fingerprint → verified
   identity → QR code → the customer adds it in *Codes* → the first code activates it.
2. **Sign in with a code** — the current code from the app.
3. **Confirm a payment** — approve in the app; a first payment to a new recipient also needs a fingerprint.
4. **Security change** — password / limit change confirmed with a fingerprint.

*Behind the scenes* lists every call made to MOTABIQ (status checks only when the status changes).
English and Arabic; switch between the production and test servers in the top bar.

## How it works

`server.mjs` (Node 20+, no dependencies) holds the provider's API key, builds the JWE
(RSA-OAEP-256 + A256GCM) for every request carrying a national number, and checks a shared demo
password (signed session cookie, 12 h). The browser only talks to this server.

## Configuration

| Variable | |
|---|---|
| `DEMO_PASSWORD` | Password for the page (required) |
| `SESSION_SECRET` | Random string for the session cookie (required) |
| `PROD_CLIENT_ID`, `PROD_CLIENT_SECRET`, `PROD_BASE_URL` | Production provider key (base URL defaults to `https://api.motabiq.ai`) |
| `TEST_CLIENT_ID`, `TEST_CLIENT_SECRET`, `TEST_BASE_URL` | Test provider key (defaults to `https://test.motabiq.ai`; on the test box use `http://backend:8080`) |
| `PORT` | Default 4300 |

An environment without a key is shown disabled. Never commit a file with these values.

## Run

```bash
set -a; . ./demo.env; set +a   # a file you keep outside the repo
node server.mjs                # http://localhost:4300
```

Hosted on the test server at `https://test.motabiq.ai/demo-bank/` (container `motabiq-demo-bank`,
env file `/opt/motabiq/demo-bank.env`, nginx `location /demo-bank/`).

The provider's plan decides which identity fields the demo can show: Yemen Demo Bank's `YID_DEMO_PLAN` (client code `RUSHD_BANK`)
includes Identity Verification with all data fields, so the name and date of birth appear.
