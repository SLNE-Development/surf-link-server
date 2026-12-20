# surf-link-server

Standalone Minecraft Java 26.4.1 server for linking an authenticated Minecraft UUID to a website account. Players authenticate in online mode and stay in configuration. No world, database, or messaging service is required.

By default, the server requires a PROXY protocol v1 or v2 header. Use a trusted TCP proxy with `send-proxy-v2` and restrict backend access to that proxy at the firewall. The forwarded address determines the per-IP rate limit. For direct Minecraft connections without HAProxy, set `PROXY_PROTOCOL=false` and restart.

## Run

Build with JDK 25. On Windows use `gradlew.bat` in place of `sh gradlew`.

```sh
sh gradlew clean build
cp .env.example .env
```

Set the HTTPS endpoint, the account page URL and the shared bearer secret in `.env`. Use the same `MINECRAFT_LINK_API_SECRET` as surf-web auth. Keep this file private. The endpoint must point directly to `/api/minecraft-link`. Redirects are disabled.

```sh
docker build -t surf-link-server:local .
docker run --rm --env-file .env -p 25565:25565 surf-link-server:local
```

For a direct JVM launch, export the environment variables first. The JVM does not load `.env` automatically.

```sh
java -jar build/libs/surf-link-server.jar
```

The default bind address is `0.0.0.0:25565`. If you change `SERVER_PORT`, update the container mapping too. Allow outbound HTTPS to Mojang session services and the website. Do not route connections through a Minecraft proxy that terminates online authentication.

## Behavior

- Paste an eight-character website code or the complete `/link CODE` copied from the account page.
- Each prompt accepts one submission. Invalid, expired and used codes reopen the form. Success, cancellation, rate limits and service failures disconnect the player.
- The session deadline includes retries and pending requests. `SESSION_TIMEOUT_SECONDS` accepts 1–120 and defaults to 120.
- Each process permits five submissions per UUID and 30 per IP per fixed minute, including malformed submissions. The website enforces its own limits.
- A request times out after five seconds. A timeout or disconnect cannot roll back a link that the website already committed. Check the account page before trying again.

## Verification

`sh gradlew test` runs local socket tests against Minestom with an offline test identity and separate HTTP contract tests against a loopback server. Production always uses Mojang authentication.

For an end-to-end check, point the server at a staging auth deployment. Use a disposable website account and Minecraft identity because redeeming a code can replace an existing link. Join with a vanilla 26.4.1 client, check the website link, submit a wrong code, then paste a fresh command. Verify the success message and the UUID on the account page. Reconnect and verify cancellation and timeout without entering a world.
