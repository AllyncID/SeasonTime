package me.allync.seasontime;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SeasonTimePlugin extends JavaPlugin implements CommandExecutor, TabCompleter {

    private static final List<String> DEFAULT_SERVERS = List.of("survival", "skyblock", "oneblock", "vanilla");
    private static final List<String> SUBCOMMANDS = List.of("reload", "list", "addserver", "removeserver", "reset", "set");
    private static final Pattern TIME_PATTERN = Pattern.compile("(\\d+)(mo|d|h|m|s)", Pattern.CASE_INSENSITIVE);

    private static final long ONE_SECOND = 1000L;
    private static final long ONE_MINUTE = 60L * ONE_SECOND;
    private static final long ONE_HOUR = 60L * ONE_MINUTE;
    private static final long ONE_DAY = 24L * ONE_HOUR;
    private static final long ONE_MONTH = 30L * ONE_DAY;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        normalizeConfig();
        registerMainCommand();
        registerPlaceholderExpansion();
        getLogger().info(getMessage("logs.enabled", "Season-Time enabled on %platform%.")
                .replace("%platform%", detectPlatformName()));
    }

    @Override
    public void onDisable() {
        getLogger().info(getMessage("logs.disabled", "Season-Time disabled."));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!hasAdminPermission(sender)) {
            sendConfigMessage(sender, NamedTextColor.RED, "messages.no-permission", "You do not have permission to use this command.");
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "reload" -> handleReload(sender);
            case "list" -> handleList(sender);
            case "addserver" -> handleAddServer(sender, args);
            case "removeserver" -> handleRemoveServer(sender, args);
            case "reset" -> handleReset(sender, args);
            case "set" -> handleSet(sender, args);
            default -> sendHelp(sender);
        }

        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!hasAdminPermission(sender)) {
            return List.of();
        }

        if (args.length == 1) {
            return filterByPrefix(SUBCOMMANDS, args[0]);
        }

        if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.ROOT);
            if (action.equals("reset") || action.equals("set") || action.equals("removeserver")) {
                return filterByPrefix(getConfiguredServerKeys(), args[1]);
            }

            if (action.equals("addserver")) {
                List<String> suggestions = new ArrayList<>(DEFAULT_SERVERS);
                suggestions.removeAll(getConfiguredServerKeys());
                return filterByPrefix(suggestions, args[1]);
            }
        }

        return List.of();
    }

    public @NotNull String getFormattedDuration(@NotNull String rawServerName) {
        String serverName = normalizeServerKey(rawServerName);
        if (serverName == null || !serverExists(serverName)) {
            return getMessage("messages.unknown-server", "Server not found.");
        }

        long startTime = getConfig().getLong(serverPath(serverName) + ".start-time", 0L);
        if (startTime <= 0L) {
            return getMessage("messages.not-started", "Season has not started yet.");
        }

        long diff = Math.max(0L, System.currentTimeMillis() - startTime);
        long months = diff / ONE_MONTH;
        diff %= ONE_MONTH;

        long days = diff / ONE_DAY;
        diff %= ONE_DAY;

        long hours = diff / ONE_HOUR;
        diff %= ONE_HOUR;

        long minutes = diff / ONE_MINUTE;
        diff %= ONE_MINUTE;

        long seconds = diff / ONE_SECOND;

        String format = months > 0
                ? getConfig().getString("formats.with-months", "%months% Months, %days% Days")
                : getConfig().getString("formats.days-only", "%days% Days, %hours% Hours");

        return format
                .replace("%months%", String.valueOf(months))
                .replace("%days%", String.valueOf(days))
                .replace("%hours%", String.valueOf(hours))
                .replace("%minutes%", String.valueOf(minutes))
                .replace("%seconds%", String.valueOf(seconds));
    }

    private void handleReload(CommandSender sender) {
        reloadConfig();
        normalizeConfig();
        sendConfigMessage(sender, NamedTextColor.GREEN, "messages.reload-success", "Season-Time configuration reloaded successfully.");
    }

    private void handleList(CommandSender sender) {
        List<String> servers = getConfiguredServerKeys();
        if (servers.isEmpty()) {
            sendConfigMessage(sender, NamedTextColor.YELLOW, "messages.no-servers", "No servers are currently registered.");
            return;
        }

        sendConfigMessage(
                sender,
                NamedTextColor.GOLD,
                "messages.server-list",
                "Registered servers: %servers%",
                "%servers%", String.join(", ", servers)
        );
    }

    private void handleAddServer(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendConfigMessage(sender, NamedTextColor.RED, "messages.usage-addserver", "Usage: /seasontime addserver <server>");
            return;
        }

        String serverName = normalizeServerKey(args[1]);
        if (serverName == null) {
            sendConfigMessage(sender, NamedTextColor.RED, "messages.invalid-server-name", "Invalid server name. Use letters, numbers, '_' or '-'.");
            return;
        }

        if (serverExists(serverName)) {
            sendConfigMessage(sender, NamedTextColor.YELLOW, "messages.server-already-exists", "Server %server% already exists.", "%server%", serverName);
            return;
        }

        getConfig().set(serverPath(serverName) + ".start-time", 0L);
        saveConfig();
        sendConfigMessage(sender, NamedTextColor.GREEN, "messages.server-added", "Server %server% was added successfully.", "%server%", serverName);
    }

    private void handleRemoveServer(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendConfigMessage(sender, NamedTextColor.RED, "messages.usage-removeserver", "Usage: /seasontime removeserver <server>");
            return;
        }

        String serverName = requireExistingServer(sender, args[1]);
        if (serverName == null) {
            return;
        }

        getConfig().set(serverPath(serverName), null);
        saveConfig();
        sendConfigMessage(sender, NamedTextColor.GREEN, "messages.server-removed", "Server %server% was removed successfully.", "%server%", serverName);
    }

    private void handleReset(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendConfigMessage(sender, NamedTextColor.RED, "messages.usage-reset", "Usage: /seasontime reset <server>");
            return;
        }

        String serverName = requireExistingServer(sender, args[1]);
        if (serverName == null) {
            return;
        }

        getConfig().set(serverPath(serverName) + ".start-time", System.currentTimeMillis());
        saveConfig();
        sendConfigMessage(sender, NamedTextColor.GREEN, "messages.server-reset", "Season timer for %server% was reset to now.", "%server%", serverName);
    }

    private void handleSet(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sendConfigMessage(sender, NamedTextColor.RED, "messages.usage-set", "Usage: /seasontime set <server> <time>");
            return;
        }

        String serverName = requireExistingServer(sender, args[1]);
        if (serverName == null) {
            return;
        }

        long duration = parseTime(args[2]);
        if (duration < 0L) {
            sendConfigMessage(sender, NamedTextColor.RED, "messages.invalid-time-format", "Invalid time format. Example: 1mo2d5h30m.");
            return;
        }

        getConfig().set(serverPath(serverName) + ".start-time", System.currentTimeMillis() - duration);
        saveConfig();
        sendConfigMessage(
                sender,
                NamedTextColor.GREEN,
                "messages.server-set",
                "Season %server% was set as if it started %time% ago.",
                "%server%", serverName,
                "%time%", args[2]
        );
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(Component.text(getMessage("help.header", "--- Season-Time Help ---"), NamedTextColor.GOLD));

        List<String> lines = getConfig().getStringList("help.lines");
        if (lines.isEmpty()) {
            lines = List.of(
                    "/st list - Show all registered servers",
                    "/st addserver <server> - Add a new server to the config",
                    "/st removeserver <server> - Remove a server from the config",
                    "/st reset <server> - Reset a server timer to now",
                    "/st set <server> <time> - Set elapsed season time",
                    "/st reload - Reload the config"
            );
        }

        for (String line : lines) {
            sender.sendMessage(Component.text(line, NamedTextColor.GRAY));
        }
    }

    private void registerMainCommand() {
        PluginCommand command = getCommand("seasontime");
        if (command == null) {
            getLogger().severe(getMessage("logs.command-missing", "Command 'seasontime' is missing from plugin.yml."));
            return;
        }

        command.setExecutor(this);
        command.setTabCompleter(this);
    }

    private void registerPlaceholderExpansion() {
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) {
            getLogger().warning(getMessage("logs.placeholder-missing", "PlaceholderAPI was not found. Placeholders will stay disabled."));
            return;
        }

        new SeasonTimePlaceholder(this, "seasontime").register();
        new SeasonTimePlaceholder(this, "hiveseason").register();
        getLogger().info(getMessage("logs.placeholder-registered", "PlaceholderAPI found. Season-Time placeholders registered successfully."));
    }

    private boolean hasAdminPermission(CommandSender sender) {
        return sender.hasPermission("seasontime.admin") || sender.hasPermission("hiveseason.admin");
    }

    private void normalizeConfig() {
        migrateLegacyServersSection();
        ensureConfigDefaults();
        saveConfig();
    }

    private void migrateLegacyServersSection() {
        ConfigurationSection legacySection = getConfig().getConfigurationSection("seasons");
        if (legacySection == null) {
            return;
        }

        for (String serverName : legacySection.getKeys(false)) {
            String newPath = serverPath(serverName) + ".start-time";
            if (!getConfig().isSet(newPath)) {
                getConfig().set(newPath, getConfig().getLong("seasons." + serverName + ".start-time", 0L));
            }
        }

        getConfig().set("seasons", null);
    }

    private void ensureConfigDefaults() {
        List<String> servers = getConfiguredServerKeys();
        if (servers.isEmpty()) {
            for (String defaultServer : DEFAULT_SERVERS) {
                getConfig().set(serverPath(defaultServer) + ".start-time", 0L);
            }
            servers = getConfiguredServerKeys();
        }

        for (String serverName : servers) {
            String path = serverPath(serverName) + ".start-time";
            if (!getConfig().isSet(path)) {
                getConfig().set(path, 0L);
            }
        }

        if (!getConfig().isSet("formats.with-months")) {
            getConfig().set("formats.with-months", "%months% Months, %days% Days");
        }

        if (!getConfig().isSet("formats.days-only")) {
            getConfig().set("formats.days-only", "%days% Days, %hours% Hours");
        }

        if (!getConfig().isSet("messages.not-started")) {
            getConfig().set("messages.not-started", "Season has not started yet.");
        }

        if (!getConfig().isSet("messages.unknown-server")) {
            getConfig().set("messages.unknown-server", "Server not found.");
        }

        if (!getConfig().isSet("messages.no-permission")) {
            getConfig().set("messages.no-permission", "You do not have permission to use this command.");
        }

        if (!getConfig().isSet("messages.reload-success")) {
            getConfig().set("messages.reload-success", "Season-Time configuration reloaded successfully.");
        }

        if (!getConfig().isSet("messages.no-servers")) {
            getConfig().set("messages.no-servers", "No servers are currently registered.");
        }

        if (!getConfig().isSet("messages.server-list")) {
            getConfig().set("messages.server-list", "Registered servers: %servers%");
        }

        if (!getConfig().isSet("messages.usage-addserver")) {
            getConfig().set("messages.usage-addserver", "Usage: /seasontime addserver <server>");
        }

        if (!getConfig().isSet("messages.invalid-server-name")) {
            getConfig().set("messages.invalid-server-name", "Invalid server name. Use letters, numbers, '_' or '-'.");
        }

        if (!getConfig().isSet("messages.server-already-exists")) {
            getConfig().set("messages.server-already-exists", "Server %server% already exists.");
        }

        if (!getConfig().isSet("messages.server-added")) {
            getConfig().set("messages.server-added", "Server %server% was added successfully.");
        }

        if (!getConfig().isSet("messages.usage-removeserver")) {
            getConfig().set("messages.usage-removeserver", "Usage: /seasontime removeserver <server>");
        }

        if (!getConfig().isSet("messages.server-removed")) {
            getConfig().set("messages.server-removed", "Server %server% was removed successfully.");
        }

        if (!getConfig().isSet("messages.usage-reset")) {
            getConfig().set("messages.usage-reset", "Usage: /seasontime reset <server>");
        }

        if (!getConfig().isSet("messages.server-reset")) {
            getConfig().set("messages.server-reset", "Season timer for %server% was reset to now.");
        }

        if (!getConfig().isSet("messages.usage-set")) {
            getConfig().set("messages.usage-set", "Usage: /seasontime set <server> <time>");
        }

        if (!getConfig().isSet("messages.invalid-time-format")) {
            getConfig().set("messages.invalid-time-format", "Invalid time format. Example: 1mo2d5h30m.");
        }

        if (!getConfig().isSet("messages.server-set")) {
            getConfig().set("messages.server-set", "Season %server% was set as if it started %time% ago.");
        }

        if (!getConfig().isSet("messages.server-not-found")) {
            getConfig().set("messages.server-not-found", "Server %server% was not found.");
        }

        if (!getConfig().isSet("help.header")) {
            getConfig().set("help.header", "--- Season-Time Help ---");
        }

        if (getConfig().getStringList("help.lines").isEmpty()) {
            getConfig().set("help.lines", List.of(
                    "/st list - Show all registered servers",
                    "/st addserver <server> - Add a new server to the config",
                    "/st removeserver <server> - Remove a server from the config",
                    "/st reset <server> - Reset a server timer to now",
                    "/st set <server> <time> - Set elapsed season time",
                    "/st reload - Reload the config"
            ));
        }

        if (!getConfig().isSet("logs.enabled")) {
            getConfig().set("logs.enabled", "Season-Time enabled on %platform%.");
        }

        if (!getConfig().isSet("logs.disabled")) {
            getConfig().set("logs.disabled", "Season-Time disabled.");
        }

        if (!getConfig().isSet("logs.command-missing")) {
            getConfig().set("logs.command-missing", "Command 'seasontime' is missing from plugin.yml.");
        }

        if (!getConfig().isSet("logs.placeholder-missing")) {
            getConfig().set("logs.placeholder-missing", "PlaceholderAPI was not found. Placeholders will stay disabled.");
        }

        if (!getConfig().isSet("logs.placeholder-registered")) {
            getConfig().set("logs.placeholder-registered", "PlaceholderAPI found. Season-Time placeholders registered successfully.");
        }
    }

    private @Nullable String requireExistingServer(CommandSender sender, String rawServerName) {
        String serverName = normalizeServerKey(rawServerName);
        if (serverName == null || !serverExists(serverName)) {
            sendConfigMessage(sender, NamedTextColor.RED, "messages.server-not-found", "Server %server% was not found.", "%server%", rawServerName);
            return null;
        }

        return serverName;
    }

    private boolean serverExists(@NotNull String serverName) {
        return getConfig().isConfigurationSection(serverPath(serverName));
    }

    private @NotNull List<String> getConfiguredServerKeys() {
        ConfigurationSection section = getConfig().getConfigurationSection("servers");
        if (section == null) {
            return new ArrayList<>();
        }

        List<String> servers = new ArrayList<>(section.getKeys(false));
        servers.sort(Comparator.naturalOrder());
        return servers;
    }

    private @Nullable String normalizeServerKey(@NotNull String rawServerName) {
        String normalized = rawServerName.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", "-")
                .replaceAll("[^a-z0-9_-]", "");

        return normalized.isBlank() ? null : normalized;
    }

    private @NotNull List<String> filterByPrefix(@NotNull Collection<String> values, @NotNull String input) {
        String loweredInput = input.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();

        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(loweredInput)) {
                matches.add(value);
            }
        }

        return matches;
    }

    private long parseTime(@NotNull String rawInput) {
        String input = rawInput.toLowerCase(Locale.ROOT).replace(" ", "");
        Matcher matcher = TIME_PATTERN.matcher(input);

        long totalMillis = 0L;
        int currentIndex = 0;
        while (matcher.find()) {
            if (matcher.start() != currentIndex) {
                return -1L;
            }

            long value = Long.parseLong(matcher.group(1));
            String unit = matcher.group(2).toLowerCase(Locale.ROOT);
            totalMillis += switch (unit) {
                case "mo" -> value * ONE_MONTH;
                case "d" -> value * ONE_DAY;
                case "h" -> value * ONE_HOUR;
                case "m" -> value * ONE_MINUTE;
                case "s" -> value * ONE_SECOND;
                default -> 0L;
            };

            currentIndex = matcher.end();
        }

        return currentIndex == input.length() && totalMillis > 0L ? totalMillis : -1L;
    }

    private @NotNull String serverPath(@NotNull String serverName) {
        return "servers." + serverName;
    }

    private @NotNull String detectPlatformName() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return "Folia";
        } catch (ClassNotFoundException ignored) {
            return "Paper";
        }
    }

    private void sendConfigMessage(@NotNull CommandSender sender, @NotNull NamedTextColor color, @NotNull String path, @NotNull String fallback, String... replacements) {
        sender.sendMessage(Component.text(applyPlaceholders(getMessage(path, fallback), replacements), color));
    }

    private @NotNull String getMessage(@NotNull String path, @NotNull String fallback) {
        return Objects.requireNonNullElse(getConfig().getString(path), fallback);
    }

    private @NotNull String applyPlaceholders(@NotNull String input, String... replacements) {
        String output = input;
        for (int index = 0; index + 1 < replacements.length; index += 2) {
            output = output.replace(replacements[index], replacements[index + 1]);
        }
        return output;
    }

    private static final class SeasonTimePlaceholder extends PlaceholderExpansion {

        private final SeasonTimePlugin plugin;
        private final String identifier;

        private SeasonTimePlaceholder(SeasonTimePlugin plugin, String identifier) {
            this.plugin = plugin;
            this.identifier = identifier;
        }

        @Override
        public @NotNull String getIdentifier() {
            return identifier;
        }

        @Override
        public @NotNull String getAuthor() {
            List<String> authors = plugin.getDescription().getAuthors();
            return authors.isEmpty() ? "Allync" : String.join(", ", authors);
        }

        @Override
        public @NotNull String getVersion() {
            return plugin.getDescription().getVersion();
        }

        @Override
        public boolean persist() {
            return true;
        }

        @Override
        public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
            return plugin.getFormattedDuration(params);
        }
    }
}
