# MollyMusic

Android source for MollyMusic, package `io.molly.music`.

Version in this tree: 0.1.12 (versionCode 13).

Debug test builds use `io.molly.music.debug`, display as `MollyMusic Debug`, and can be installed alongside an existing fixed-key build without replacing its data.

Signing keys are not included. Point `MOLLYMUSIC_SIGNING_DIR` at the folder that holds the fixed keystores, or place them outside the repository. Do not commit keystores or passwords.

`local.properties` is machine-specific and is not included. Set `sdk.dir` to the local Android SDK.
