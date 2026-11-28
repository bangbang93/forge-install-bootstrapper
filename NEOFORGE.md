# NeoForge bootstrapper

`NeoForgeInstaller.java` is a separate entry point for modern NeoForge. The
original `ForgeInstaller.java` is unchanged.

The bootstrapper loads the original installer with an isolated class loader,
overrides its installation profile and version JSON resources in memory, and
forwards the original argument array to `SimpleInstaller.main(args)`. The
original installer JAR is not modified or repackaged. Installer classes retain
their original code source so embedded installation data remains accessible.

Maven artifact URLs use the hardcoded
`https://bmclapi2.bangbang93.com/maven/` base. Original checksums, sizes and
processors are preserved. This does not rely on the installer's `--mirror`
option, which does not rewrite dependency URLs in the tested installers.

## Build and run

Requires JDK 21 and an original NeoForge installer JAR. Compile this entry point
separately from the legacy Forge entry point:

```powershell
$installer = 'C:\path\to\neoforge-26.2.0.95-installer.jar'
javac -cp $installer -d out-neoforge src/com/bangbang93/NeoForgeInstaller.java
jar --create --file neoforge-install-bootstrapper.jar -C out-neoforge .
java -cp "neoforge-install-bootstrapper.jar;$installer" com.bangbang93.NeoForgeInstaller --help
java -cp "neoforge-install-bootstrapper.jar;$installer" com.bangbang93.NeoForgeInstaller --installServer C:\path\to\server
```

On Linux/macOS, use `:` instead of `;` in the runtime classpath.
Arguments are interpreted by the original installer, not by this bootstrapper.

## Scope and validation

- Only Maven `downloads.artifact` URLs are mapped. Unknown artifact hosts are
  rejected instead of silently bypassing the mirror.
- Vanilla metadata, the vanilla server JAR, classifiers and downloads initiated
  by processors are not mapped. This is not a fully mirrored/offline installer.
- No processors are removed; in particular, mapping download tasks remain intact.
- The GUI loader remains open after `main` returns, but GUI/client installation
  has not been tested.
- Native `--help` was verified with NeoForge 26.2.0.95.
- Native `--installServer` completed with exit code 0 and the original installer
  message `The server installed successfully` for both NeoForge **26.2.0.95**
  (Minecraft 26.2) and **21.1.268** (Minecraft 1.21.1), using JDK 21.0.2.
- Full-install tests used JVM HTTP/HTTPS proxy properties. Their success is not
  evidence that all requests use BMCLAPI or work without a proxy.
- Tests did not start Minecraft or accept the EULA.
