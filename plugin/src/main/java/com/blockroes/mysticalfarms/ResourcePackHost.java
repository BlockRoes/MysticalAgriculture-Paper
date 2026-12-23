package com.blockroes.mysticalfarms;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Раздаёт встроенный ресурс-пак по HTTP и отправляет его игроку при входе.
 * Публичный хост берётся из конфига; если он пуст — из адреса, по которому клиент зашёл на сервер.
 */
public final class ResourcePackHost implements Listener {

    public static final int DEFAULT_PORT = 8163;
    public static final String ZIP_NAME = "MysticalFarms-ResourcePack.zip";
    private static final String CLASSPATH_ZIP = "/" + ZIP_NAME;
    private static final UUID PACK_ID = UUID.fromString("6f2c1d8a-4b77-4e2a-9c31-8a1f0b6d5e42");

    private final MysticalFarmsPlugin plugin;
    private HttpServer server;
    private Path zipFile;
    private byte[] sha1;
    private String sha1Hex;
    private int port;
    private String publicHost;
    private String configuredUrl;
    private boolean required;

    public ResourcePackHost(MysticalFarmsPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        if (!plugin.getConfig().getBoolean("resource_pack.enabled", true)) {
            plugin.getLogger().info("Раздача ресурс-пака выключена (resource_pack.enabled: false).");
            return;
        }
        this.port = plugin.getConfig().getInt("resource_pack.port", DEFAULT_PORT);
        this.publicHost = plugin.getConfig().getString("resource_pack.public_host", "");
        if (this.publicHost != null) {
            this.publicHost = this.publicHost.trim();
        }
        this.configuredUrl = plugin.getConfig().getString("resource-pack-url", "");
        if (this.configuredUrl != null) {
            this.configuredUrl = this.configuredUrl.trim();
        }
        this.required = plugin.getConfig().getBoolean("resource_pack.required", false);
        try {
            extractZip();
            this.sha1 = sha1(zipFile);
            this.sha1Hex = HexFormat.of().formatHex(sha1);
            server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
            server.createContext("/" + ZIP_NAME, this::serveZip);
            server.createContext("/", this::serveIndex);
            server.setExecutor(null);
            server.start();
            plugin.getLogger().info("Ресурс-пак раздаётся на порту " + port + ", SHA-1 " + sha1Hex
                    + (configuredUrl == null || configuredUrl.isEmpty()
                    ? ". resource-pack-url пуст — URL собирается из хоста и порта " + port + "."
                    : ". resource-pack-url=" + configuredUrl));
        } catch (IOException | NoSuchAlgorithmException ex) {
            plugin.getLogger().severe("Не удалось запустить раздачу ресурс-пака: " + ex.getMessage());
            stop();
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    public boolean isRunning() {
        return server != null && sha1 != null;
    }

    public String sha1Hex() {
        return sha1Hex;
    }

    public int port() {
        return port;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!isRunning()) {
            return;
        }
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> send(player), 20L);
    }

    public void send(Player player) {
        if (!isRunning() || player == null || !player.isOnline()) {
            return;
        }
        String url = packUrl(player);
        if (url == null) {
            plugin.getLogger().warning("Не удалось собрать URL ресурс-пака для " + player.getName()
                    + ". Укажите resource-pack-url в config.yml и перезапустите сервер.");
            return;
        }
        ResourcePackInfo info = ResourcePackInfo.resourcePackInfo()
                .id(PACK_ID)
                .uri(URI.create(url))
                .hash(sha1Hex)
                .build();
        ResourcePackRequest request = ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .required(required)
                .replace(true)
                .prompt(Component.text("MysticalFarms: ресурспак сервера"))
                .build();
        player.sendResourcePacks(request);
    }

    String packUrl(Player player) {
        if (configuredUrl != null && !configuredUrl.isEmpty()) {
            return configuredUrl;
        }
        String host = publicHost;
        if (host == null || host.isEmpty()) {
            if (player.getVirtualHost() != null) {
                host = player.getVirtualHost().getHostString();
            }
        }
        if (host == null || host.isBlank()) {
            return null;
        }
        host = host.trim();
        if (host.startsWith("[") && host.endsWith("]")) {
            // already bracketed IPv6
        } else if (host.contains(":") && !host.contains(".")) {
            host = "[" + host + "]";
        }
        return "http://" + host + ":" + port + "/" + ZIP_NAME;
    }

    private void extractZip() throws IOException {
        plugin.getDataFolder().mkdirs();
        zipFile = plugin.getDataFolder().toPath().resolve(ZIP_NAME);
        try (InputStream in = ResourcePackHost.class.getResourceAsStream(CLASSPATH_ZIP)) {
            if (in == null) {
                throw new IOException("В jar нет " + ZIP_NAME);
            }
            Files.copy(in, zipFile, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static byte[] sha1(Path file) throws IOException, NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        digest.update(Files.readAllBytes(file));
        return digest.digest();
    }

    private void serveZip(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
        if (!method.equals("GET") && !method.equals("HEAD")) {
            exchange.sendResponseHeaders(405, -1);
            exchange.close();
            return;
        }
        byte[] body = Files.readAllBytes(zipFile);
        exchange.getResponseHeaders().set("Content-Type", "application/zip");
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + ZIP_NAME + "\"");
        if (method.equals("HEAD")) {
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private void serveIndex(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            exchange.close();
            return;
        }
        byte[] body = ("MysticalFarms resource pack: /" + ZIP_NAME + "\n").getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }
}
