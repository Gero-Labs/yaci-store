# Vendored Gero builds

A file-based Maven repository for dependency builds Gero needs before upstream releases them. `build.gradle`
serves versions ending in `-geroN` of the listed `com.bloxbean.cardano` modules from here and from nowhere else.

## yaci 0.5.0-pre17-gero2

- Modules: `yaci`, `yaci-core`, `yaci-helper`, `yaci-events-core`.
- Source: tag `gero-0.5.0-pre17-gero2` of https://github.com/Gero-Labs/yaci, which is upstream
  `0.5.0-pre17` (bloxbean/yaci `next` @ 613c6ec4) plus the two commits of bloxbean/yaci#267 and the version bump.
- Fix: `HandshakeAgent` builds ProposedVersions once per live connection. Since pre15 an agent's state moves only
  when the write completes, and `Session.handshake()` polls every 100 ms, so on a busy startup the client
  sent ProposedVersions twice. cardano-node 11 then closes the mux (`UnknownMiniProtocol
  (MiniProtocolNum 0)`) and yaci never syncs. gero2 records the channel it proposed on instead of a flag: gero1's flag could be
  used up by a poll between an agent's reset and the reconnect attaching the new channel, which left the new
  connection without a proposal.
- Built with JDK 25: `./gradlew clean publishToMavenLocal` (signing not required), then the jar, pom, module
  and sources files copied here. `SHA256SUMS` lists their hashes.

Remove this repository entry and the files once upstream releases a yaci version with the fix.
