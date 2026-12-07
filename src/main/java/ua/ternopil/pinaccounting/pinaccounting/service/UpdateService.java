package ua.ternopil.pinaccounting.pinaccounting.service;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.stage.Stage;
import ua.ternopil.pinaccounting.pinaccounting.controller.UpdateDialogController;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;

/** Checks public GitHub Releases without interfering with offline use. */
public class UpdateService {
    public static final String CURRENT_VERSION = "1.0.1";

    private static final String GITHUB_OWNER = "Cutols";
    private static final String GITHUB_REPO = "PinAccounting";
    private static final String API_VERSION = "2022-11-28";
    private static final URI LATEST_RELEASE_URI = URI.create(
            "https://api.github.com/repos/" + GITHUB_OWNER + "/" + GITHUB_REPO + "/releases/latest");
    private static final String DOWNLOAD_URL_PREFIX = "https://github.com/" + GITHUB_OWNER + "/" + GITHUB_REPO
            + "/releases/download/";
    private final BooleanSupplier beforeInstallerStart;

    public UpdateService() {
        this(() -> true);
    }

    public UpdateService(BooleanSupplier beforeInstallerStart) {
        this.beforeInstallerStart = beforeInstallerStart;
    }

    public boolean prepareForInstallerRestart() {
        return beforeInstallerStart.getAsBoolean();
    }

    public void checkForUpdatesAsync(Stage owner) {
        CompletableFuture.supplyAsync(this::findLatestRelease)
                .thenAccept(release -> {
                    if (release == null || compareVersions(release.version(), CURRENT_VERSION) <= 0) return;
                    Platform.runLater(() -> {
                        if (owner.isShowing()) UpdateDialogController.show(owner, this, release);
                    });
                })
                .exceptionally(ignored -> null);
    }

    private ReleaseInfo findLatestRelease() {
        try {
            HttpRequest request = HttpRequest.newBuilder(LATEST_RELEASE_URI)
                    .timeout(Duration.ofSeconds(5))
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", API_VERSION)
                    .GET()
                    .build();
            HttpResponse<String> response = createHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return null;

            JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
            String version = cleanVersion(stringProperty(release, "tag_name"));
            String notes = stringProperty(release, "body");
            if (notes.isBlank()) notes = "Опис змін відсутній.";
            JsonArray assets = release.has("assets") && release.get("assets").isJsonArray()
                    ? release.getAsJsonArray("assets") : new JsonArray();

            for (JsonElement element : assets) {
                if (!element.isJsonObject()) continue;
                JsonObject asset = element.getAsJsonObject();
                String name = stringProperty(asset, "name");
                String url = stringProperty(asset, "browser_download_url");
                if (name.toLowerCase(Locale.ROOT).endsWith(".exe") && isTrustedDownloadUrl(url)) {
                    return new ReleaseInfo(version, notes, name, URI.create(url));
                }
            }
        } catch (Exception ignored) {
            // Updates are optional; network, API, and parsing errors are intentionally silent.
        }
        return null;
    }

    public Task<Path> createInstallerDownloadTask(ReleaseInfo release) {
        return new Task<>() {
            @Override
            protected Path call() throws Exception {
                if (!isTrustedDownloadUrl(release.assetUrl().toString())) {
                    throw new IOException("Untrusted update download URL.");
                }

                HttpRequest request = HttpRequest.newBuilder(release.assetUrl())
                        .timeout(Duration.ofSeconds(5))
                        .header("Accept", "application/octet-stream")
                        .GET()
                        .build();
                HttpResponse<InputStream> response = createHttpClient()
                        .send(request, HttpResponse.BodyHandlers.ofInputStream());
                if (response.statusCode() != 200) {
                    response.body().close();
                    throw new IOException("GitHub returned HTTP " + response.statusCode());
                }

                Path tempDirectory = Path.of(System.getProperty("java.io.tmpdir"));
                String safeName = release.assetName().replaceAll("[^A-Za-z0-9._-]", "_");
                Path downloaded = Files.createTempFile(tempDirectory, "PinAccounting-update-", "-" + safeName);
                boolean complete = false;
                long totalBytes = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                long copied = 0;
                try (InputStream input = response.body(); var output = Files.newOutputStream(downloaded)) {
                    byte[] buffer = new byte[16 * 1024];
                    int count;
                    while ((count = input.read(buffer)) > 0) {
                        if (isCancelled()) throw new InterruptedException("Update download cancelled.");
                        output.write(buffer, 0, count);
                        copied += count;
                        if (totalBytes > 0) {
                            updateProgress(copied, totalBytes);
                            updateMessage(Math.min(100, (int) (copied * 100 / totalBytes)) + "%");
                        } else {
                            updateProgress(-1, 1);
                            updateMessage("Завантаження…");
                        }
                    }
                    if (copied == 0) throw new IOException("The update installer is empty.");
                    complete = true;
                    updateProgress(1, 1);
                    updateMessage("100%");
                    return downloaded;
                } finally {
                    if (!complete) Files.deleteIfExists(downloaded);
                }
            }
        };
    }

    private static boolean isTrustedDownloadUrl(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && "github.com".equalsIgnoreCase(uri.getHost())
                    && value.startsWith(DOWNLOAD_URL_PREFIX);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static HttpClient createHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    private static String stringProperty(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }

    private static String cleanVersion(String tag) {
        String version = tag == null ? "" : tag.trim();
        if (version.startsWith("v") || version.startsWith("V")) version = version.substring(1);
        return version;
    }

    static int compareVersions(String left, String right) {
        String[] first = numericVersionParts(left);
        String[] second = numericVersionParts(right);
        int count = Math.max(first.length, second.length);
        for (int index = 0; index < count; index++) {
            String a = index < first.length ? first[index] : "0";
            String b = index < second.length ? second[index] : "0";
            int comparison = compareNumericParts(a, b);
            if (comparison != 0) return comparison;
        }
        return 0;
    }

    private static String[] numericVersionParts(String version) {
        if (version == null || !version.matches("\\d+(?:\\.\\d+)*")) return new String[0];
        return version.split("\\.");
    }

    private static int compareNumericParts(String first, String second) {
        String a = first.replaceFirst("^0+(?!$)", "");
        String b = second.replaceFirst("^0+(?!$)", "");
        int lengthComparison = Integer.compare(a.length(), b.length());
        return lengthComparison != 0 ? lengthComparison : a.compareTo(b);
    }

    public record ReleaseInfo(String version, String notes, String assetName, URI assetUrl) {
    }
}
