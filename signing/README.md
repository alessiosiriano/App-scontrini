# Signing certificate

`certificate-sha256.txt` is the public SHA-256 fingerprint of the release signing certificate (not a secret).
The release workflow refuses to publish an APK signed with any other key. Never change it: a new key would
make updates impossible to install over the existing app.
