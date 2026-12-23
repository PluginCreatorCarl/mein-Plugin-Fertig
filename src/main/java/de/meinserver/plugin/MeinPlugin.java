package de.meinserver.plugin;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.text.SimpleDateFormat;
import java.util.*;

public final class MeinPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private final Map<UUID, String> playerRanks = new HashMap<>();
    private final Map<UUID, Map<String, Location>> homes = new HashMap<>();
    private final Map<UUID, List<Location>> claims = new HashMap<>();
    private final Map<UUID, Double> economy = new HashMap<>();
    private final Map<UUID, Boolean> vanished = new HashMap<>();
    private final Map<UUID, Long> auszeitUntil = new HashMap<>();
    private final List<LogEntry> teamLogs = new ArrayList<>();
    private final Map<UUID, UUID> tradeRequests = new HashMap<>();
    private final Map<UUID, TradeSession> activeTrades = new HashMap<>();
    private final Map<UUID, Long> dailyCooldowns = new HashMap<>();

    private static class LogEntry {
        String timestamp, playerName, command;
        LogEntry(String t, String p, String c) { this.timestamp = t; this.playerName = p; this.command = c; }
    }

    private static class TradeSession {
        UUID p1, p2;
        Inventory inventory;
        boolean p1Ready = false, p2Ready = false, countingDown = false;
        TradeSession(UUID p1, UUID p2, Inventory inventory) { this.p1 = p1; this.p2 = p2; this.inventory = inventory; }
    }

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        for (String cmd : new String[]{"rang", "sethome", "home", "claim", "fly", "vanish", "auszeit", "gamemode", "invsee", "ecsee", "tp", "tphere", "geld", "pay", "teamlog", "trade", "belohnung", "rtp", "befehle", "ränge", "lookup"}) {
            if (getCommand(cmd) != null) {
                getCommand(cmd).setExecutor(this);
                getCommand(cmd).setTabCompleter(this);
            }
        }
    }

    @Override
    public void onDisable() {}

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) return true;
        Player p = (Player) sender;
        UUID uuid = p.getUniqueId();
        String rank = playerRanks.getOrDefault(uuid, "Spieler");

        if (List.of("sup", "mod", "admin", "owner").contains(rank.toLowerCase())) {
            String cmdLine = label + (args.length > 0 ? " " + String.join(" ", args) : "");
            teamLogs.add(0, new LogEntry(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()), p.getName(), cmdLine));
        }

        String cmdName = command.getName().toLowerCase();

        if (cmdName.equals("rang")) {
            if (args.length < 2) { p.sendMessage(ChatColor.RED + "Verwendung: /rang <Spieler> <Rang>"); return true; }
            Player target = Bukkit.getPlayer(args[0]);
            if (target == null) { p.sendMessage(ChatColor.RED + "Spieler nicht gefunden."); return true; }
            playerRanks.put(target.getUniqueId(), args[1]);
            p.sendMessage(ChatColor.GREEN + "Rang von " + target.getName() + " auf " + args[1] + " gesetzt.");
        } else if (cmdName.equals("ränge")) {
            p.sendMessage(ChatColor.GOLD + "=== Verfügbare Ränge ===");
            p.sendMessage(ChatColor.YELLOW + "- Spieler, Legende, Sup, Mod, Admin, Owner");
        } else if (cmdName.equals("befehle")) {
            p.sendMessage(ChatColor.GOLD + "=== Befehlsübersicht ===");
            p.sendMessage(ChatColor.YELLOW + "[Allgemein]: /geld, /pay, /rtp, /trade, /belohnung, /ränge, /befehle");
            p.sendMessage(ChatColor.YELLOW + "[Spieler]: /home, /sethome, /claim");
            p.sendMessage(ChatColor.YELLOW + "[Legende+]: /back");
            p.sendMessage(ChatColor.YELLOW + "[Team/Admin]: /rang, /fly, /vanish, /auszeit, /gamemode, /invsee, /ecsee, /tp, /tphere, /teamlog, /lookup");
        } else if (cmdName.equals("lookup")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /lookup <Spieler>"); return true; }
            Player target = Bukkit.getPlayer(args[0]);
            if (target == null) { p.sendMessage(ChatColor.RED + "Spieler offline."); return true; }
            p.sendMessage(ChatColor.GREEN + "Lookup für " + target.getName() + ": Rang=" + playerRanks.getOrDefault(target.getUniqueId(), "Spieler"));
        } else if (cmdName.equals("sethome")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /sethome <Name>"); return true; }
            homes.computeIfAbsent(uuid, k -> new HashMap<>()).put(args[0], p.getLocation());
            p.sendMessage(ChatColor.GREEN + "Home gesetzt!");
        } else if (cmdName.equals("home")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /home <Name>"); return true; }
            Location loc = homes.getOrDefault(uuid, Collections.emptyMap()).get(args[0]);
            if (loc == null) { p.sendMessage(ChatColor.RED + "Home existiert nicht."); return true; }
            p.teleport(loc);
            p.sendMessage(ChatColor.GREEN + "Teleportiert!");
        } else if (cmdName.equals("claim")) {
            claims.computeIfAbsent(uuid, k -> new ArrayList<>()).add(p.getLocation());
            p.sendMessage(ChatColor.GREEN + "Bereich geclaimt!");
        } else if (cmdName.equals("fly")) {
            boolean allow = !p.getAllowFlight();
            p.setAllowFlight(allow);
            p.sendMessage(ChatColor.YELLOW + "Flugmodus: " + (allow ? "An" : "Aus"));
        } else if (cmdName.equals("vanish")) {
            boolean v = !vanished.getOrDefault(uuid, false);
            vanished.put(uuid, v);
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (v) online.hidePlayer(this, p); else online.showPlayer(this, p);
            }
            p.sendMessage(ChatColor.YELLOW + "Vanish: " + (v ? "An" : "Aus"));
        } else if (cmdName.equals("auszeit")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /auszeit <Spieler>"); return true; }
            Player target = Bukkit.getPlayer(args[0]);
            if (target == null) { p.sendMessage(ChatColor.RED + "Spieler nicht online."); return true; }
            auszeitUntil.put(target.getUniqueId(), System.currentTimeMillis() + 600000);
            target.sendMessage(ChatColor.RED + "Du wurdest für 10 Minuten in eine Auszeit geschickt!");
            p.sendMessage(ChatColor.GREEN + "Auszeit erteilt.");
        } else if (cmdName.equals("gamemode")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /gamemode <mode>"); return true; }
            try {
                p.setGameMode(org.bukkit.GameMode.valueOf(args[0].toUpperCase()));
                p.sendMessage(ChatColor.GREEN + "Spielmodus geändert.");
            } catch (Exception e) { p.sendMessage(ChatColor.RED + "Ungültiger Modus."); }
        } else if (cmdName.equals("invsee")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /invsee <Spieler>"); return true; }
            Player target = Bukkit.getPlayer(args[0]);
            if (target != null) p.openInventory(target.getInventory());
        } else if (cmdName.equals("ecsee")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /ecsee <Spieler>"); return true; }
            Player target = Bukkit.getPlayer(args[0]);
            if (target != null) p.openInventory(target.getEnderChest());
        } else if (cmdName.equals("tp")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /tp <Spieler>"); return true; }
            Player target = Bukkit.getPlayer(args[0]);
            if (target != null) p.teleport(target.getLocation());
        } else if (cmdName.equals("tphere")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /tphere <Spieler>"); return true; }
            Player target = Bukkit.getPlayer(args[0]);
            if (target != null) target.teleport(p.getLocation());
        } else if (cmdName.equals("geld")) {
            p.sendMessage(ChatColor.GOLD + "Kontostand: " + economy.getOrDefault(uuid, 0.0) + " $");
        } else if (cmdName.equals("pay")) {
            if (args.length < 2) { p.sendMessage(ChatColor.RED + "Verwendung: /pay <Spieler> <Betrag>"); return true; }
            Player target = Bukkit.getPlayer(args[0]);
            if (target == null) { p.sendMessage(ChatColor.RED + "Spieler offline."); return true; }
            try {
                double amount = Double.parseDouble(args[1]);
                double bal = economy.getOrDefault(uuid, 0.0);
                if (bal < amount) { p.sendMessage(ChatColor.RED + "Nicht genug Geld."); return true; }
                economy.put(uuid, bal - amount);
                economy.put(target.getUniqueId(), economy.getOrDefault(target.getUniqueId(), 0.0) + amount);
                p.sendMessage(ChatColor.GREEN + "Geld überwiesen.");
            } catch (Exception e) { p.sendMessage(ChatColor.RED + "Ungültiger Betrag."); }
        } else if (cmdName.equals("teamlog")) {
            if (!rank.equalsIgnoreCase("owner")) {
                p.sendMessage(ChatColor.RED + "Dazu hast du keine Rechte!");
                return true;
            }
            Inventory inv = Bukkit.createInventory(null, 54, "TeamLog");
            int slot = 0;
            for (LogEntry entry : teamLogs) {
                if (slot >= 54) break;
                if (args.length > 0 && !entry.playerName.equalsIgnoreCase(args[0])) continue;
                ItemStack item = new ItemStack(Material.PAPER);
                ItemMeta meta = item.getItemMeta();
                meta.setDisplayName(ChatColor.YELLOW + entry.playerName);
                meta.setLore(Arrays.asList(ChatColor.GRAY + entry.timestamp, ChatColor.WHITE + entry.command));
                item.setItemMeta(meta);
                inv.setItem(slot++, item);
            }
            p.openInventory(inv);
        } else if (cmdName.equals("trade")) {
            if (args.length < 1) { p.sendMessage(ChatColor.RED + "Verwendung: /trade <Spieler> oder /trade accept"); return true; }
            if (args[0].equalsIgnoreCase("accept")) {
                UUID targetUUID = tradeRequests.remove(uuid);
                if (targetUUID == null) { p.sendMessage(ChatColor.RED + "Keine offene Anfrage."); return true; }
                Player target = Bukkit.getPlayer(targetUUID);
                if (target == null) { p.sendMessage(ChatColor.RED + "Spieler offline."); return true; }
                Inventory tradeInv = Bukkit.createInventory(null, 36, "Handel");
                ItemStack gray = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
                ItemMeta gm = gray.getItemMeta(); gm.setDisplayName(" "); gray.setItemMeta(gm);
                for (int i : new int[]{4,13,22,31}) tradeInv.setItem(i, gray);
                ItemStack red = new ItemStack(Material.RED_STAINED_GLASS_PANE);
                ItemMeta rm = red.getItemMeta(); rm.setDisplayName(ChatColor.RED + "Nicht bereit"); red.setItemMeta(rm);
                tradeInv.setItem(35, red);
                tradeInv.setItem(26, red);
                TradeSession session = new TradeSession(target.getUniqueId(), uuid, tradeInv);
                activeTrades.put(target.getUniqueId(), session);
                activeTrades.put(uuid, session);
                target.openInventory(tradeInv);
                p.openInventory(tradeInv);
            } else {
                Player target = Bukkit.getPlayer(args[0]);
                if (target == null) { p.sendMessage(ChatColor.RED + "Spieler nicht online."); return true; }
                tradeRequests.put(target.getUniqueId(), uuid);
                p.sendMessage(ChatColor.GREEN + "Anfrage gesendet.");
                target.sendMessage(ChatColor.YELLOW + p.getName() + " möchte handeln! Klicke zum Annehmen: ");
                net.md_5.bungee.api.chat.TextComponent btn = new net.md_5.bungee.api.chat.TextComponent("[Annehmen]");
                btn.setColor(net.md_5.bungee.api.ChatColor.GREEN);
                btn.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/trade accept"));
                target.spigot().sendMessage(btn);
            }
        } else if (cmdName.equals("belohnung")) {
            long now = System.currentTimeMillis();
            long last = dailyCooldowns.getOrDefault(uuid, 0L);
            long cooldown = 24L * 60L * 60L * 1000L;
            if (now - last < cooldown) {
                long diff = cooldown - (now - last);
                long hours = diff / (1000L * 60L * 60L);
                long minutes = (diff / (1000L * 60L)) % 60;
                p.sendMessage(ChatColor.RED + "Du musst noch " + hours + " Stunden und " + minutes + " Minuten warten!");
                return true;
            }
            dailyCooldowns.put(uuid, now);
            double roll = new Random().nextDouble() * 100.0;
            ItemStack reward = null;
            String rewardName = "";
            double moneyReward = 0;

            if (roll < 0.5) {
                reward = new ItemStack(Material.NETHERITE_INGOT, 1);
                rewardName = "1 Netherite-Barren";
            } else if (roll < 3.0) {
                reward = new ItemStack(Material.DIAMOND, 5);
                rewardName = "5 Diamanten";
            } else if (roll < 8.0) {
                reward = new ItemStack(Material.EXPERIENCE_BOTTLE, 64);
                rewardName = "64 XP-Flaschen";
            } else if (roll < 15.0) {
                reward = new ItemStack(Material.IRON_INGOT, 5);
                rewardName = "5 Eisenbarren";
            } else if (roll < 25.0) {
                reward = new ItemStack(Material.IRON_INGOT, 3);
                rewardName = "3 Eisenbarren";
            } else if (roll < 40.0) {
                reward = new ItemStack(Material.EXPERIENCE_BOTTLE, 32);
                rewardName = "32 XP-Flaschen";
            } else if (roll < 65.0) {
                moneyReward = 10000.0;
                rewardName = "10.000 Ingame-Geld";
            } else {
                reward = new ItemStack(Material.COOKED_BEEF, 16);
                rewardName = "16 gebratene Steaks";
            }

            if (moneyReward > 0) {
                economy.put(uuid, economy.getOrDefault(uuid, 0.0) + moneyReward);
            } else if (reward != null) {
                Map<Integer, ItemStack> leftover = p.getInventory().addItem(reward);
                for (ItemStack drop : leftover.values()) {
                    p.getWorld().dropItem(p.getLocation(), drop);
                }
            }

            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
            p.sendMessage(ChatColor.GOLD + "Du hast folgende Belohnung erhalten: " + ChatColor.YELLOW + rewardName + "!");
        } else if (cmdName.equals("rtp")) {
            Random random = new Random();
            int x = random.nextInt(2000) - 1000;
            int z = random.nextInt(2000) - 1000;
            int y = p.getWorld().getHighestBlockYAt(x, z);
            Location rtpLoc = new Location(p.getWorld(), x + 0.5, y + 1, z + 0.5);
            p.teleport(rtpLoc);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            p.sendMessage(ChatColor.GREEN + "Du wurdest an einen zufälligen Ort teleportiert!");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        String cmdName = command.getName().toLowerCase();
        if (cmdName.equals("rang")) {
            if (args.length == 1) {
                for (Player pl : Bukkit.getOnlinePlayers()) completions.add(pl.getName());
            } else if (args.length == 2) {
                completions.addAll(Arrays.asList("Spieler", "Legende", "Sup", "Mod", "Admin", "Owner"));
            }
        } else if (cmdName.equals("trade") || cmdName.equals("auszeit") || cmdName.equals("invsee") || cmdName.equals("ecsee") || cmdName.equals("tp") || cmdName.equals("tphere") || cmdName.equals("pay") || cmdName.equals("lookup")) {
            if (args.length == 1) {
                for (Player pl : Bukkit.getOnlinePlayers()) completions.add(pl.getName());
            }
            if (cmdName.equals("pay") && args.length == 2) {
                completions.add("100");
                completions.add("1000");
            }
        } else if (cmdName.equals("gamemode")) {
            if (args.length == 1) {
                completions.addAll(Arrays.asList("SURVIVAL", "CREATIVE", "ADVENTURE", "SPECTATOR"));
            }
        }
        return completions;
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent e) {
        if (e.getAction() == Action.PHYSICAL && e.getClickedBlock() != null && e.getClickedBlock().getType() == Material.LIGHT_WEIGHTED_PRESSURE_PLATE) {
            Player p = e.getPlayer();
            Block b = e.getClickedBlock();
            for (int i = 1; i <= 50; i++) {
                Block above = b.getRelative(BlockFace.UP, i);
                if (above.getType() == Material.LIGHT_WEIGHTED_PRESSURE_PLATE && above.getRelative(BlockFace.UP).getType() == Material.AIR && above.getRelative(BlockFace.UP, 2).getType() == Material.AIR) {
                    p.teleport(above.getLocation().add(0.5, 1, 0.5));
                    p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
                    break;
                }
            }
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        Location loc = p.getLocation();
        String worldName = loc.getWorld() != null ? loc.getWorld().getName() : "Unbekannt";
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();
        
        p.sendMessage(ChatColor.RED + "Du bist gestorben bei X: " + x + ", Y: " + y + ", Z: " + z + " (Welt: " + worldName + ")");
        p.sendMessage(ChatColor.GRAY + "Hinweis: Ab dem Rang Legende kannst du /back nutzen, um zu deinen Todeskoordinaten zurückzukehren.");
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player)) return;
        Player p = (Player) e.getWhoClicked();
        TradeSession session = activeTrades.get(p.getUniqueId());
        if (session != null && e.getInventory().equals(session.inventory)) {
            if (session.countingDown) { e.setCancelled(true); return; }
            int slot = e.getRawSlot();
            if (slot < 36) {
                boolean isP1 = p.getUniqueId().equals(session.p1);
                boolean isLeft = (slot % 9) < 4;
                boolean isDivider = (slot % 9) == 4;
                boolean isButton = (slot == 26 || slot == 35);
                if (isDivider) { e.setCancelled(true); return; }
                if (isP1 && !isLeft && !isButton) { e.setCancelled(true); return; }
                if (!isP1 && isLeft && !isButton) { e.setCancelled(true); return; }
                if (isButton) {
                    e.setCancelled(true);
                    if (isP1) session.p1Ready = !session.p1Ready; else session.p2Ready = !session.p2Ready;
                    ItemStack btnItem = new ItemStack(session.p1Ready && isP1 || session.p2Ready && !isP1 ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE);
                    ItemMeta m = btnItem.getItemMeta();
                    m.setDisplayName(btnItem.getType() == Material.LIME_STAINED_GLASS_PANE ? ChatColor.GREEN + "Bereit" : ChatColor.RED + "Nicht bereit");
                    btnItem.setItemMeta(m);
                    session.inventory.setItem(26, btnItem);
                    session.inventory.setItem(35, btnItem);

                    if (session.p1Ready && session.p2Ready && !session.countingDown) {
                        session.countingDown = true;
                        new BukkitRunnable() {
                            int count = 5;
                            @Override
                            public void run() {
                                Player player1 = Bukkit.getPlayer(session.p1);
                                Player player2 = Bukkit.getPlayer(session.p2);
                                if (player1 == null || player2 == null || activeTrades.get(session.p1) != session) {
                                    cancel();
                                    return;
                                }
                                if (count > 0) {
                                    player1.playSound(player1.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
                                    player2.playSound(player2.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1f);
                                    count--;
                                } else {
                                    cancel();
                                    activeTrades.remove(session.p1);
                                    activeTrades.remove(session.p2);
                                    player1.closeInventory();
                                    player2.closeInventory();
                                    player1.sendMessage(ChatColor.GREEN + "Handel erfolgreich abgeschlossen!");
                                    player2.sendMessage(ChatColor.GREEN + "Handel erfolgreich abgeschlossen!");
                                }
                            }
                        }.runTaskTimer(this, 0L, 20L);
                    }
                }
            }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player)) return;
        TradeSession session = activeTrades.remove(e.getPlayer().getUniqueId());
        if (session != null) {
            activeTrades.remove(session.p1);
            activeTrades.remove(session.p2);
            Player p1 = Bukkit.getPlayer(session.p1);
            Player p2 = Bukkit.getPlayer(session.p2);
            if (p1 != null) p1.closeInventory();
            if (p2 != null) p2.closeInventory();
        }
    }
}
