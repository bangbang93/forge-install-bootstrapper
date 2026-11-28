package com.bangbang93;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.lang.reflect.InvocationTargetException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Side-load original NeoForge installer classes with mirrored JSON resources. */
public class NeoForgeInstaller {
  private static final URI BMCLAPI_MAVEN = URI.create("https://bmclapi2.bangbang93.com/maven/");

  public static void main(String[] args) throws Exception {
    URL installer = Class.forName("net.minecraftforge.installer.SimpleInstaller", false,
      NeoForgeInstaller.class.getClassLoader()).getProtectionDomain().getCodeSource().getLocation();
    // No parent installer classes: Util must resolve resources through this loader.
    // Classes retain the original installer CodeSource (including embedded data).
    // Keep this loader alive for GUI callbacks after SimpleInstaller.main returns.
    URLClassLoader loader = new URLClassLoader(new URL[] {installer}, ClassLoader.getPlatformClassLoader()) {
      private final Map<String, byte[]> resources = new HashMap<>();
      {
        JsonObject profile = readJson("install_profile.json");
        String versionPath = member(profile, "json").getAsString();
        if (versionPath.startsWith("/")) versionPath = versionPath.substring(1);
        JsonObject version = readJson(versionPath);
        int count = rewriteLibraries(profile) + rewriteLibraries(version);
        resources.put("install_profile.json", profile.toString().getBytes(StandardCharsets.UTF_8));
        resources.put(versionPath, version.toString().getBytes(StandardCharsets.UTF_8));
        System.out.println("BMCLAPI Maven artifacts remapped: " + count
          + "; vanilla metadata/server and processor requests are not remapped");
      }

      private JsonObject readJson(String name) throws Exception {
        try (InputStream stream = super.getResourceAsStream(name)) {
          if (stream == null) throw new IllegalArgumentException("Missing installer resource: " + name);
          return JsonParser.parseReader(new StringReader(new String(stream.readAllBytes(), StandardCharsets.UTF_8))).getAsJsonObject();
        }
      }

      @Override
      public InputStream getResourceAsStream(String name) {
        byte[] bytes = resources.get(name);
        return bytes == null ? super.getResourceAsStream(name) : new ByteArrayInputStream(bytes);
      }
    };
    {
      Thread thread = Thread.currentThread();
      ClassLoader previous = thread.getContextClassLoader();
      thread.setContextClassLoader(loader);
      try {
        // Do not parse, consume or append arguments. NeoForge owns the CLI.
        loader.loadClass("net.minecraftforge.installer.SimpleInstaller")
          .getMethod("main", String[].class).invoke(null, (Object) args);
      } catch (InvocationTargetException e) {
        Throwable cause = e.getCause();
        if (cause instanceof Exception) throw (Exception) cause;
        if (cause instanceof Error) throw (Error) cause;
        throw new RuntimeException(cause);
      } finally {
        thread.setContextClassLoader(previous);
      }
    }
  }

  private static int rewriteLibraries(JsonObject document) {
    JsonElement libraryElement = member(document, "libraries");
    if (libraryElement == null) return 0;
    JsonArray libraries = libraryElement.getAsJsonArray();
    int count = 0;
    for (JsonElement element : libraries) {
      JsonObject library = element.getAsJsonObject();
      JsonObject downloads = library.getAsJsonObject("downloads");
      if (downloads == null) continue;
      JsonObject artifact = downloads.getAsJsonObject("artifact");
      if (artifact == null || member(artifact, "url") == null || member(artifact, "url").getAsString().isEmpty()) continue;
      String host = URI.create(member(artifact, "url").getAsString()).getHost();
      if (!"maven.neoforged.net".equals(host) && !"libraries.minecraft.net".equals(host)) {
        throw new IllegalArgumentException("Unmapped Maven host: " + host);
      }
      URI mapped = BMCLAPI_MAVEN.resolve(member(artifact, "path").getAsString());
      if (!mapped.toString().startsWith(BMCLAPI_MAVEN.toString())) {
        throw new IllegalArgumentException("Artifact escapes mirror base: " + artifact);
      }
      artifact.addProperty("url", mapped.toString());
      // Leave SHA1, size, processors and all other profile data untouched.
      count++;
    }
    return count;
  }

  // NeoForge's minimized Gson omits JsonObject.get/has convenience methods.
  private static JsonElement member(JsonObject object, String name) {
    for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
      if (entry.getKey().equals(name)) return entry.getValue();
    }
    return null;
  }
}
