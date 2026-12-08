package com.brunnen.vp.usecase.mcp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;

/** Explicit local outputs; existing files and symbolic links are never replaced. */
final class DocumentationFiles {
  private DocumentationFiles() {}

  static Path output(String value, String extension) throws IOException {
    if (value == null || value.trim().isEmpty()) {
      throw new IllegalArgumentException("An absolute output path is required.");
    }
    Path path = Path.of(value).normalize();
    if (!path.isAbsolute()
        || path.getFileName() == null
        || !path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(extension)) {
      throw new IllegalArgumentException("Output must be an absolute " + extension + " path.");
    }
    rejectLinks(path);
    if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
      throw new IllegalArgumentException("Output already exists; choose a new path: " + path);
    }
    String configuredRoot = System.getProperty("vp.mcp.outputDir");
    if (configuredRoot != null) {
      Path root = Path.of(configuredRoot).toAbsolutePath().normalize();
      rejectLinks(root);
      if (!path.startsWith(root)) {
        throw new IllegalArgumentException("Output must be inside vp.mcp.outputDir: " + root);
      }
    }
    return path;
  }

  static void prepareParent(Path path) throws IOException {
    rejectLinks(path);
    Files.createDirectories(path.getParent());
    rejectLinks(path);
    if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
      throw new IllegalArgumentException("Output already exists: " + path);
    }
  }

  private static void rejectLinks(Path path) throws IOException {
    for (Path part = path; part != null; part = part.getParent()) {
      if (Files.isSymbolicLink(part)) {
        throw new IllegalArgumentException("Symbolic links are not accepted in output paths.");
      }
      // On Windows, also reject directory junctions and other reparse-point redirects.
      if (Files.exists(part, LinkOption.NOFOLLOW_LINKS)
          && !part.toRealPath().equals(part.toRealPath(LinkOption.NOFOLLOW_LINKS))) {
        throw new IllegalArgumentException("Redirected output paths are not accepted.");
      }
    }
  }
}
