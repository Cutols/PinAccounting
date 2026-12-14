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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Checks public GitHub Releases without interfering with offline use. */
public class UpdateService {
    public static final String CURRENT_VERSION = "1.0.4";

    private static final String GITHUB_OWNER = "Cutols";
    private static final String GITHUB_REPO = "PinAccounting";
    private static final String API_VERSION = "2022-11-28";
    private static final String USER_AGENT = "PinAccounting/" + CURRENT_VERSION + " (Windows)";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration CHECK_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofMinutes(5);
    private static final int CHECK_MAX_ATTEMPTS = 2;
    private static final long RETRY_DELAY_MS = 800L;
    private static final long MAX_LOG_BYTES = 128 * 1024L;
    private static final DateTimeFormatter LOG_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern ASSET_LINK_PATTERN = Pattern.compile(
            "href=[\"'](/" + Pattern.quote(GITHUB_OWNER) + "/" + Pattern.quote(GITHUB_REPO)
                    + "/releases/download/[^\"']+\\.exe)[\"']",
            Pattern.CASE_INSENSITIVE);

    private static final URI LATEST_RELEASE_API_URI = URI.create(
            "https://api.github.com/repos/" + GITHUB_OWNER + "/" + GITHUB_REPO + "/releases/latest");
    private static final URI LATEST_RELEASE_WEB_URI = URI.create(
            "https://github.com/" + GITHUB_OWNER + "/" + GITHUB_REPO + "/releases/latest");
    private static final String DOWNLOAD_URL_PREFIX = "https://github.com/" + GITHUB_OWNER + "/" + GITHUB_REPO
            + "/releases/download/";
    private static final String DEFAULT_SETUP_NAME = "PinAccountingSetup.exe";

    private final BooleanSupplier beforeInstallerStart;
    private final Path logFile;
    private boolean dialogShowing;

    public enum CheckStatus {
        UPDATE_AVAILABLE,
        UP_TO_DATE,
        FAILED
    }

    public record CheckResult(CheckStatus status, ReleaseInfo release, String detail) {
    }

    public UpdateService() {
        this(() -> true);
    }

    public UpdateService(BooleanSupplier beforeInstallerStart) {
        this(beforeInstallerStart, Path.of(System.getProperty("user.home"), ".sewing-payroll", "update.log"));
    }

    UpdateService(BooleanSupplier beforeInstallerStart, Path logFile) {
        this.beforeInstallerStart = beforeInstallerStart;
        this.logFile = logFile;
    }

    public boolean prepareForInstallerRestart() {
        return beforeInstallerStart.getAsBoolean();
    }

    public void checkForUpdatesAsync(Stage owner) {
        checkForUpdatesAsync(result -> {
            if (result.status() == CheckStatus.UPDATE_AVAILABLE && result.release() != null) {
                showUpdateDialog(owner, result.release());
            }
        });
    }

    public void checkForUpdatesAsync(Consumer<CheckResult> onComplete) {
        CompletableFuture.supplyAsync(this::checkLatestRelease)
                .exceptionally(error -> {
                    log("Check threw unexpected error: " + error);
                    return new CheckResult(CheckStatus.FAILED, null, error.getMessage());
                })
                .thenAccept(result -> Platform.runLater(() -> onComplete.accept(result)));
    }

    public void showUpdateDialog(Stage owner, ReleaseInfo release) {
        if (owner == null || !owner.isShowing() || release == null || dialogShowing) return;
        dialogShowing = true;
        try {
            UpdateDialogController.show(owner, this, release);
        } finally {
            dialogShowing = false;
        }
    }

    CheckResult checkLatestRelease() {
        ReleaseLookup apiLookup = queryLatestViaApiWithRetry();
        ReleaseInfo release = apiLookup.release();
        String source = "api";

        if (release == null && apiLookup.shouldFallbackToWeb()) {
            ReleaseInfo fallback = findLatestReleaseViaWebRedirect();
            if (fallback != null) {
                release = fallback;
                source = "web-fallback";
            }
        }

        if (release == null) {
            log("Check failed (current=" + CURRENT_VERSION + "): " + apiLookup.detail());
            return new CheckResult(CheckStatus.FAILED, null, apiLookup.detail());
        }

        int cmp = compareVersions(release.version(), CURRENT_VERSION);
        if (cmp <= 0) {
            String msg = "Up to date via " + source + " (current=" + CURRENT_VERSION + ", latest=" + release.version() + ")";
            log(msg);
            return new CheckResult(CheckStatus.UP_TO_DATE, release, msg);
        }

        String msg = "Update available via " + source + " (current=" + CURRENT_VERSION + ", latest=" + release.version() + ")";
        log(msg);
        return new CheckResult(CheckStatus.UPDATE_AVAILABLE, release, msg);
    }

    private ReleaseLookup queryLatestViaApiWithRetry() {
        HttpClient client = createHttpClient(HttpClient.Redirect.NORMAL);
        String lastDetail = "unknown error";
        for (int attempt = 1; attempt <= CHECK_MAX_ATTEMPTS; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder(LATEST_RELEASE_API_URI)
                        .timeout(CHECK_TIMEOUT)
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/vnd.github+json")
                        .header("X-GitHub-Api-Version", API_VERSION)
                        .GET()
                        .build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                int code = response.statusCode();
                if (code == 200) {
                    ReleaseInfo parsed = parseApiReleaseJson(response.body());
                    if (parsed != null) return new ReleaseLookup(parsed, false, "HTTP 200");
                    return new ReleaseLookup(null, true, "HTTP 200 without valid .exe asset or version");
                }
                lastDetail = "API HTTP " + code;
                if (code == 403 || code == 429) {
                    return new ReleaseLookup(null, true, lastDetail + " (rate limit/forbidden)");
                }
                if (code == 404) {
                    return new ReleaseLookup(null, true, lastDetail + " (no published latest release)");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return new ReleaseLookup(null, false, "Interrupted");
            } catch (Exception exception) {
                lastDetail = exception.getClass().getSimpleName() + ": " + exception.getMessage();
            }

            if (attempt < CHECK_MAX_ATTEMPTS) {
                try {
                    Thread.sleep(RETRY_DELAY_MS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return new ReleaseLookup(null, false, "Interrupted");
                }
            }
        }
        return new ReleaseLookup(null, true, lastDetail);
    }

    private ReleaseInfo parseApiReleaseJson(String json) {
        JsonObject release = JsonParser.parseString(json).getAsJsonObject();
        String tagName = stringProperty(release, "tag_name");
        String version = cleanVersion(tagName);
        if (numericVersionParts(version).length == 0) {
            log("Ignoring non-numeric API tag_name: '" + tagName + "'");
            return null;
        }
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
        return null;
    }

    private ReleaseInfo findLatestReleaseViaWebRedirect() {
        try {
            HttpClient noRedirectClient = createHttpClient(HttpClient.Redirect.NEVER);
            HttpRequest redirectRequest = HttpRequest.newBuilder(LATEST_RELEASE_WEB_URI)
                    .timeout(CHECK_TIMEOUT)
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();
            HttpResponse<Void> redirectResponse = noRedirectClient.send(
                    redirectRequest, HttpResponse.BodyHandlers.discarding());
            int status = redirectResponse.statusCode();
            if (status < 300 || status >= 400) {
                log("Web fallback unexpected HTTP " + status);
                return null;
            }
            String location = redirectResponse.headers().firstValue("Location").orElse("");
            String tag = extractTagFromRedirectLocation(location);
            String version = cleanVersion(tag);
            if (tag.isBlank() || numericVersionParts(version).length == 0) {
                log("Web fallback could not parse tag from Location: '" + location + "'");
                return null;
            }

            HttpClient normalClient = createHttpClient(HttpClient.Redirect.NORMAL);
            URI assetUri = findExeAssetFromExpandedAssets(normalClient, tag);
            if (assetUri == null) {
                URI defaultAsset = URI.create(DOWNLOAD_URL_PREFIX + tag + "/" + DEFAULT_SETUP_NAME);
                if (isTrustedDownloadUrl(defaultAsset.toString()) && urlExists(normalClient, defaultAsset)) {
                    assetUri = defaultAsset;
                }
            }
            if (assetUri == null) {
                log("Web fallback found tag '" + tag + "' but no .exe asset");
                return null;
            }
            String path = assetUri.getPath();
            String assetName = path.substring(path.lastIndexOf('/') + 1);
            return new ReleaseInfo(version, "Опис змін відсутній.", assetName, assetUri);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception exception) {
            log("Web fallback failed: " + exception.getClass().getSimpleName() + ": " + exception.getMessage());
            return null;
        }
    }

    static String extractTagFromRedirectLocation(String location) {
        if (location == null || location.isBlank()) return "";
        String marker = "/releases/tag/";
        int idx = location.indexOf(marker);
        if (idx < 0) return "";
        String tail = location.substring(idx + marker.length());
        int q = tail.indexOf('?');
        if (q >= 0) tail = tail.substring(0, q);
        int hash = tail.indexOf('#');
        if (hash >= 0) tail = tail.substring(0, hash);
        return tail.trim();
    }

    private URI findExeAssetFromExpandedAssets(HttpClient client, String tag) {
        try {
            URI assetsUri = URI.create("https://github.com/" + GITHUB_OWNER + "/" + GITHUB_REPO
                    + "/releases/expanded_assets/" + tag);
            HttpRequest request = HttpRequest.newBuilder(assetsUri)
                    .timeout(CHECK_TIMEOUT)
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return null;
            Matcher matcher = ASSET_LINK_PATTERN.matcher(response.body());
            while (matcher.find()) {
                String candidate = "https://github.com" + matcher.group(1);
                if (isTrustedDownloadUrl(candidate)) {
                    return URI.create(candidate);
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Fall through to default setup name probe.
        }
        return null;
    }

    private boolean urlExists(HttpClient client, URI uri) {
        try {
            HttpRequest head = HttpRequest.newBuilder(uri)
                    .timeout(CHECK_TIMEOUT)
                    .header("User-Agent", USER_AGENT)
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .build();
            int code = client.send(head, HttpResponse.BodyHandlers.discarding()).statusCode();
            return code >= 200 && code < 400;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }

    public Task<Path> createInstallerDownloadTask(ReleaseInfo release) {
        return new Task<>() {
            @Override
            protected Path call() throws Exception {
                if (!isTrustedDownloadUrl(release.assetUrl().toString())) {
                    throw new IOException("Untrusted update download URL.");
                }

                HttpRequest request = HttpRequest.newBuilder(release.assetUrl())
                        .timeout(DOWNLOAD_TIMEOUT)
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/octet-stream")
                        .GET()
                        .build();
                HttpResponse<InputStream> response = createHttpClient(HttpClient.Redirect.NORMAL)
                        .send(request, HttpResponse.BodyHandlers.ofInputStream());
                if (response.statusCode() != 200) {
                    response.body().close();
                    log("Download HTTP " + response.statusCode() + " from " + release.assetUrl());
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
                    log("Downloaded installer (" + copied + " bytes) to " + downloaded);
                    return downloaded;
                } finally {
                    if (!complete) Files.deleteIfExists(downloaded);
                }
            }
        };
    }

    private void log(String message) {
        if (logFile == null) return;
        try {
            Path parent = logFile.getParent();
            if (parent != null) Files.createDirectories(parent);
            if (Files.exists(logFile) && Files.size(logFile) > MAX_LOG_BYTES) {
                Files.deleteIfExists(logFile);
            }
            String line = "[" + LocalDateTime.now().format(LOG_TIME_FORMAT) + "] " + message + System.lineSeparator();
            Files.writeString(logFile, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException | RuntimeException ignored) {
            // Diagnostics must never fail the application.
        }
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

    private static HttpClient createHttpClient(HttpClient.Redirect redirect) {
        return HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(redirect)
                .build();
    }

    private static String stringProperty(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }

    static String cleanVersion(String tag) {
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

    private record ReleaseLookup(ReleaseInfo release, boolean shouldFallbackToWeb, String detail) {
    }

    public record ReleaseInfo(String version, String notes, String assetName, URI assetUrl) {
    }
}
