package com.tanooj.paymentnotifier;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PaymentNotifierClient implements ClientModInitializer {
    private static final Pattern PAYMENT = Pattern.compile("^([A-Za-z0-9_]{1,16})\\s+paid you\\s+\\$\\s*([0-9]+(?:\\.[0-9]+)?\\s*[KkMmBb]?)\\s*$");
    private static final BigDecimal MINIMUM = new BigDecimal("25000000");
    private static final long DISPLAY_MILLIS = 6500L;
    private static final int MAX_VISIBLE = 5;
    private static final int HUD_LEFT = 14;
    private static final int HUD_TOP = 58;
    private static final int FACE_SIZE = 28;
    private static final int ROW_HEIGHT = 38;
    private static final int PAYMENT_GREEN = 0xFF55C65A;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.US);
    private static final Deque<Payment> PAYMENTS = new ArrayDeque<>();
    private static String lastRawMessage = "";
    private static long lastRawMessageAt = 0L;

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> handleServerMessage(message.getString()));
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, boundChatType, timestamp) -> handleServerMessage(message.getString()));
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("paymentnotifier", "payment_popups"), PaymentNotifierClient::render);
    }

    private static void handleServerMessage(String raw) {
        long receivedAt = Util.getMillis();
        synchronized (PaymentNotifierClient.class) {
            if (raw.equals(lastRawMessage) && receivedAt - lastRawMessageAt < 500L) return;
            lastRawMessage = raw;
            lastRawMessageAt = receivedAt;
        }
        Matcher matcher = PAYMENT.matcher(raw.trim());
        if (!matcher.matches()) return; // Ignores outgoing transfers and unrelated server rewards.

        String player = matcher.group(1);
        BigDecimal amount = parseAmount(matcher.group(2));
        if (amount == null) return;

        // Keep the timestamped chat record for every incoming payment, including small ones.
        String time = LocalTime.now().format(CLOCK);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui != null) {
            String chatLine = "[" + time + "] " + player + " paid you $" + compact(amount);
            minecraft.gui.getChat().addClientSystemMessage(Component.literal(chatLine));
        }

        // 25M is accepted; payments below it remain in chat but do not create a HUD popup.
        if (amount.compareTo(MINIMUM) < 0) return;

        String category = classify(amount);
        long now = Util.getMillis();
        synchronized (PAYMENTS) {
            PAYMENTS.addFirst(new Payment(player, amount, category, now));
            while (PAYMENTS.size() > MAX_VISIBLE) PAYMENTS.removeLast();
        }
    }

    private static BigDecimal parseAmount(String raw) {
        String value = raw.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        BigDecimal multiplier = BigDecimal.ONE;
        if (value.endsWith("K")) { multiplier = new BigDecimal("1000"); value = value.substring(0, value.length() - 1); }
        else if (value.endsWith("M")) { multiplier = new BigDecimal("1000000"); value = value.substring(0, value.length() - 1); }
        else if (value.endsWith("B")) { multiplier = new BigDecimal("1000000000"); value = value.substring(0, value.length() - 1); }
        try { return new BigDecimal(value).multiply(multiplier); }
        catch (NumberFormatException ignored) { return null; }
    }

    private static String classify(BigDecimal amount) {
        if (isSteppedRange(amount, new BigDecimal("101000000"), new BigDecimal("901000000"), new BigDecimal("100000000"))
                || isSteppedRange(amount, new BigDecimal("1100000000"), new BigDecimal("5100000000"), new BigDecimal("1000000000"))) {
            return "BLACKJACK";
        }
        if (isSteppedRange(amount, new BigDecimal("52000000"), new BigDecimal("92000000"), new BigDecimal("10000000"))
                || isSteppedRange(amount, new BigDecimal("102000000"), new BigDecimal("902000000"), new BigDecimal("100000000"))
                || isSteppedRange(amount, new BigDecimal("1200000000"), new BigDecimal("5200000000"), new BigDecimal("1000000000"))) {
            return "ARROW";
        }
        return "PAPER";
    }

    private static boolean isSteppedRange(BigDecimal value, BigDecimal start, BigDecimal end, BigDecimal step) {
        if (value.compareTo(start) < 0 || value.compareTo(end) > 0) return false;
        BigDecimal remainder = value.subtract(start).remainder(step);
        return remainder.compareTo(BigDecimal.ZERO) == 0;
    }

    private static String compact(BigDecimal amount) {
        BigDecimal billion = new BigDecimal("1000000000");
        BigDecimal million = new BigDecimal("1000000");
        BigDecimal thousand = new BigDecimal("1000");
        if (amount.compareTo(billion) >= 0) return trim(amount.divide(billion, 2, RoundingMode.DOWN)) + "B";
        if (amount.compareTo(million) >= 0) return trim(amount.divide(million, 2, RoundingMode.DOWN)) + "M";
        if (amount.compareTo(thousand) >= 0) return trim(amount.divide(thousand, 2, RoundingMode.DOWN)) + "K";
        return amount.stripTrailingZeros().toPlainString();
    }

    private static String trim(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        long now = Util.getMillis();
        int y = HUD_TOP;
        int shown = 0;
        synchronized (PAYMENTS) {
            PAYMENTS.removeIf(payment -> now - payment.receivedAt() > DISPLAY_MILLIS);
            for (Payment payment : PAYMENTS) {
                if (shown++ >= MAX_VISIBLE) break;
                int headX = HUD_LEFT;
                int textX = HUD_LEFT + FACE_SIZE + 8;
                // Transparent HUD: no panel or background rectangle.
                Minecraft minecraft = Minecraft.getInstance();
                PlayerInfo playerInfo = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(payment.player());
                if (playerInfo != null) {
                    PlayerFaceExtractor.extractRenderState(graphics, playerInfo.getSkin(), headX, y, FACE_SIZE);
                } else {
                    drawPixelAvatar(graphics, headX, y, payment.player());
                }
                graphics.text(Minecraft.getInstance().font, Component.literal(payment.player()), textX, y + 1, 0xFFFFFFFF);
                String line = "$" + compact(payment.amount()) + " - " + titleCase(payment.category());
                graphics.text(Minecraft.getInstance().font, Component.literal(line), textX, y + 13, PAYMENT_GREEN);
                y += ROW_HEIGHT;
            }
        }
    }

    // Small pixel-art fallback used only when the sender is not present in the client player list.
    private static void drawPixelAvatar(GuiGraphicsExtractor g, int x, int y, String name) {
        int hash = name.hashCode();
        int hair = 0xFF000000 | (0x40 + ((hash >>> 16) & 0x7F)) << 16 | (0x30 + ((hash >>> 8) & 0x5F)) << 8 | (0x20 + (hash & 0x4F));
        g.fill(x, y, x + 28, y + 28, 0xFFB98768);
        g.fill(x, y, x + 28, y + 9, hair);
        g.fill(x + 5, y + 12, x + 10, y + 17, 0xFF263B80);
        g.fill(x + 18, y + 12, x + 23, y + 17, 0xFF263B80);
        g.fill(x + 10, y + 22, x + 18, y + 24, 0xFF704638);
    }

    private static String titleCase(String category) {
        return switch (category) {
            case "BLACKJACK" -> "Blackjack";
            case "ARROW" -> "Arrow";
            default -> "Paper";
        };
    }

    private record Payment(String player, BigDecimal amount, String category, long receivedAt) { }
}
