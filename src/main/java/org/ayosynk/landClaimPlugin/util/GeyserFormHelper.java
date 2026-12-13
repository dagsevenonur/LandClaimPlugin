package org.ayosynk.landClaimPlugin.util;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Reflection-based helper for sending Bedrock forms via Geyser 2.x / Floodgate 2.x
 * Cumulus API ({@code org.geysermc.cumulus.form.*}) without a hard compile/runtime dependency.
 */
public final class GeyserFormHelper {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private static volatile boolean initialized = false;
    private static volatile boolean available = false;

    // Cached reflection handles
    private static Object senderApiInstance = null; // GeyserApi or FloodgateApi
    private static Class<?> formClass = null;
    private static Class<?> simpleFormClass = null;
    private static Class<?> customFormClass = null;
    private static Class<?> modalFormClass = null;
    private static Class<?> customResponseClass = null;
    private static Class<?> simpleResponseClass = null;
    private static Class<?> modalResponseClass = null;

    private GeyserFormHelper() {}

    private static synchronized void init() {
        if (initialized) return;
        initialized = true;

        // 1. Resolve API sender: prefer GeyserApi 2.x, fallback to FloodgateApi 2.x
        senderApiInstance = tryInvokeStatic("org.geysermc.geyser.api.GeyserApi", "api");
        if (senderApiInstance == null) {
            senderApiInstance = tryInvokeStatic("org.geysermc.floodgate.api.FloodgateApi", "getInstance");
        }
        if (senderApiInstance == null) {
            senderApiInstance = tryInvokeStatic("org.geysermc.geyser.spigot.GeyserSpigotPlugin", "getInstance");
        }
        if (senderApiInstance == null) {
            return;
        }

        // 2. Resolve Cumulus 2.x form classes (standard for Geyser 2.x / Floodgate 2.x)
        formClass = tryLoad("org.geysermc.cumulus.form.Form");
        simpleFormClass = tryLoad("org.geysermc.cumulus.form.SimpleForm");
        customFormClass = tryLoad("org.geysermc.cumulus.form.CustomForm");
        modalFormClass = tryLoad("org.geysermc.cumulus.form.ModalForm");
        customResponseClass = tryLoad("org.geysermc.cumulus.response.CustomFormResponse");
        simpleResponseClass = tryLoad("org.geysermc.cumulus.response.SimpleFormResponse");
        modalResponseClass = tryLoad("org.geysermc.cumulus.response.ModalFormResponse");

        // 3. Fallback to legacy Cumulus 1.x / Geyser form packages if 2.x isn't present
        if (formClass == null) {
            formClass = tryLoad("org.geysermc.cumulus.Form");
            simpleFormClass = tryLoad("org.geysermc.cumulus.SimpleForm");
            customFormClass = tryLoad("org.geysermc.cumulus.CustomForm");
            modalFormClass = tryLoad("org.geysermc.cumulus.ModalForm");
            customResponseClass = tryLoad("org.geysermc.cumulus.response.CustomFormResponse");
            simpleResponseClass = tryLoad("org.geysermc.cumulus.response.SimpleFormResponse");
            modalResponseClass = tryLoad("org.geysermc.cumulus.response.ModalFormResponse");
        }

        available = formClass != null
                && (simpleFormClass != null || customFormClass != null || modalFormClass != null);
    }

    private static Object tryInvokeStatic(String className, String methodName) {
        try {
            Class<?> cls = Class.forName(className);
            Method m = cls.getMethod(methodName);
            return m.invoke(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Class<?> tryLoad(String fqn) {
        try {
            return Class.forName(fqn);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * @return {@code true} if a Geyser/Floodgate Cumulus form API was successfully resolved at runtime.
     */
    public static boolean isAvailable() {
        init();
        return available;
    }

    /**
     * Returns {@code true} only when {@code config.geyserForms} is enabled, a Geyser/Floodgate
     * form API is available, and the target player is a Bedrock player.
     */
    public static boolean shouldUseForms(Player player) {
        if (player == null) return false;
        LandClaimPlugin plugin = LandClaimPlugin.getInstance();
        if (plugin != null && plugin.getConfigManager() != null
                && plugin.getConfigManager().getPluginConfig() != null
                && !plugin.getConfigManager().getPluginConfig().geyserForms) {
            return false;
        }
        return isAvailable() && GeyserHelper.isBedrockPlayer(player);
    }

    // ---------------------------------------------------------------------
    // CustomForm (text input)
    // ---------------------------------------------------------------------

    public static void sendCustomFormTextInput(Player player, String title, String content,
                                                String label, String defaultText,
                                                Consumer<String> onResponse) {
        if (!isAvailable() || customFormClass == null || player == null || !player.isOnline()) {
            safeAccept(onResponse, null);
            return;
        }

        AtomicBoolean completed = new AtomicBoolean(false);
        Consumer<String> once = val -> {
            if (completed.compareAndSet(false, true)) {
                safeAccept(onResponse, val);
            }
        };

        try {
            Object builder = customFormClass.getMethod("builder").invoke(null);
            invokeIfPresent(builder, "title", String.class, toBedrockText(title));
            if (content != null && !content.isEmpty()) {
                invokeIfPresent(builder, "label", String.class, toBedrockText(content));
            }

            String cleanLabel = toBedrockText(label);
            String safeDefault = defaultText != null ? defaultText : "";

            // Cumulus 2.x: input(String text, String placeholder, String defaultText)
            Method input3 = findMethod(builder.getClass(), "input", String.class, String.class, String.class);
            if (input3 != null) {
                input3.invoke(builder, cleanLabel, "", safeDefault);
            } else {
                Method input2 = findMethod(builder.getClass(), "input", String.class, String.class);
                if (input2 != null) {
                    input2.invoke(builder, cleanLabel, safeDefault);
                }
            }

            Consumer<Object> responseHandler = response -> {
                try {
                    Object value = extractCustomInput(response, cleanLabel);
                    once.accept(value == null ? null : value.toString());
                } catch (Throwable t) {
                    once.accept(null);
                }
            };

            invokeIfPresent(builder, "validResultHandler", Consumer.class, responseHandler);
            Runnable closed = () -> once.accept(null);
            if (!invokeIfPresent(builder, "closedOrInvalidResultHandler", Runnable.class, closed)) {
                invokeIfPresent(builder, "closedHandler", Runnable.class, closed);
            }

            Object form = builder.getClass().getMethod("build").invoke(builder);
            if (!dispatchForm(player, form)) {
                once.accept(null);
            }
        } catch (Throwable t) {
            once.accept(null);
        }
    }

    private static Object extractCustomInput(Object response, String label) throws Exception {
        Class<?> cls = customResponseClass != null ? customResponseClass : response.getClass();
        // Cumulus 2.x standard: asInput(int index)
        Method asInput = findMethod(cls, "asInput", int.class);
        if (asInput != null) {
            return asInput.invoke(response, 0);
        }
        // Fallback: next()
        Method next = findMethod(cls, "next");
        if (next != null) {
            return next.invoke(response);
        }
        // Legacy fallback: input(int) or input(String)
        Method byIndex = findMethod(cls, "input", int.class);
        if (byIndex != null) {
            return byIndex.invoke(response, 0);
        }
        Method byLabel = findMethod(cls, "input", String.class);
        if (byLabel != null) {
            return byLabel.invoke(response, label);
        }
        return null;
    }

    // ---------------------------------------------------------------------
    // SimpleForm (buttons)
    // ---------------------------------------------------------------------

    public static void sendSimpleForm(Player player, String title, String content,
                                       List<String> buttonLabels, IntConsumer onResponse) {
        if (!isAvailable() || simpleFormClass == null || player == null || !player.isOnline()) {
            safeAcceptInt(onResponse, -1);
            return;
        }

        AtomicBoolean completed = new AtomicBoolean(false);
        IntConsumer once = val -> {
            if (completed.compareAndSet(false, true)) {
                safeAcceptInt(onResponse, val);
            }
        };

        try {
            Object builder = simpleFormClass.getMethod("builder").invoke(null);
            invokeIfPresent(builder, "title", String.class, toBedrockText(title));
            if (content != null && !content.isEmpty()) {
                invokeIfPresent(builder, "content", String.class, toBedrockText(content));
            }

            Method buttonMethod = findMethod(builder.getClass(), "button", String.class);
            if (buttonMethod != null && buttonLabels != null) {
                for (String label : buttonLabels) {
                    buttonMethod.invoke(builder, toBedrockText(label));
                }
            }

            Consumer<Object> responseHandler = response -> {
                try {
                    int clicked = -1;
                    Class<?> cls = simpleResponseClass != null ? simpleResponseClass : response.getClass();
                    Method getter = findMethod(cls, "clickedButtonId");
                    if (getter == null) {
                        getter = findMethod(cls, "clickedButton");
                    }
                    if (getter != null) {
                        Object result = getter.invoke(response);
                        if (result instanceof Number num) {
                            clicked = num.intValue();
                        }
                    }
                    once.accept(clicked);
                } catch (Throwable t) {
                    once.accept(-1);
                }
            };

            invokeIfPresent(builder, "validResultHandler", Consumer.class, responseHandler);
            Runnable closed = () -> once.accept(-1);
            if (!invokeIfPresent(builder, "closedOrInvalidResultHandler", Runnable.class, closed)) {
                invokeIfPresent(builder, "closedHandler", Runnable.class, closed);
            }

            Object form = builder.getClass().getMethod("build").invoke(builder);
            if (!dispatchForm(player, form)) {
                once.accept(-1);
            }
        } catch (Throwable t) {
            once.accept(-1);
        }
    }

    // ---------------------------------------------------------------------
    // ModalForm (yes/no)
    // ---------------------------------------------------------------------

    public static void sendModalForm(Player player, String title, String content,
                                      String confirmText, String denyText,
                                      Consumer<Boolean> onResponse) {
        if (!isAvailable() || modalFormClass == null || player == null || !player.isOnline()) {
            safeAccept(onResponse, Boolean.FALSE);
            return;
        }

        AtomicBoolean completed = new AtomicBoolean(false);
        Consumer<Boolean> once = val -> {
            if (completed.compareAndSet(false, true)) {
                safeAccept(onResponse, val);
            }
        };

        try {
            Object builder = modalFormClass.getMethod("builder").invoke(null);
            invokeIfPresent(builder, "title", String.class, toBedrockText(title));
            invokeIfPresent(builder, "content", String.class, toBedrockText(content));

            String cleanConfirm = toBedrockText(confirmText);
            String cleanDeny = toBedrockText(denyText);

            // Cumulus 2.x uses button1(String) and button2(String)
            if (!invokeIfPresent(builder, "button1", String.class, cleanConfirm)) {
                invokeIfPresent(builder, "confirmButton", String.class, cleanConfirm);
            }
            if (!invokeIfPresent(builder, "button2", String.class, cleanDeny)) {
                invokeIfPresent(builder, "denyButton", String.class, cleanDeny);
            }

            Consumer<Object> responseHandler = response -> {
                try {
                    boolean confirmed = extractModalConfirmed(response);
                    once.accept(confirmed);
                } catch (Throwable t) {
                    once.accept(Boolean.FALSE);
                }
            };

            invokeIfPresent(builder, "validResultHandler", Consumer.class, responseHandler);
            Runnable closed = () -> once.accept(Boolean.FALSE);
            if (!invokeIfPresent(builder, "closedOrInvalidResultHandler", Runnable.class, closed)) {
                invokeIfPresent(builder, "closedHandler", Runnable.class, closed);
            }

            Object form = builder.getClass().getMethod("build").invoke(builder);
            if (!dispatchForm(player, form)) {
                once.accept(Boolean.FALSE);
            }
        } catch (Throwable t) {
            once.accept(Boolean.FALSE);
        }
    }

    private static boolean extractModalConfirmed(Object response) throws Exception {
        Class<?> cls = modalResponseClass != null ? modalResponseClass : response.getClass();
        // Cumulus 2.x: clickedFirst() returns true if button1 was clicked
        Method clickedFirst = findMethod(cls, "clickedFirst");
        if (clickedFirst != null) {
            Object res = clickedFirst.invoke(response);
            if (res instanceof Boolean b) return b;
        }
        Method clickedButtonId = findMethod(cls, "clickedButtonId");
        if (clickedButtonId != null) {
            Object res = clickedButtonId.invoke(response);
            if (res instanceof Number n) return n.intValue() == 0;
        }
        Method confirmed = findMethod(cls, "confirmed");
        if (confirmed == null) confirmed = findMethod(cls, "result");
        if (confirmed != null) {
            Object res = confirmed.invoke(response);
            if (res instanceof Boolean b) return b;
        }
        return false;
    }

    // ---------------------------------------------------------------------
    // Dispatch & Reflection helpers
    // ---------------------------------------------------------------------

    /**
     * Dispatches a built Cumulus {@code Form} to the player.
     * Geyser 2.x and Floodgate 2.x both expose {@code sendForm(UUID, Form)}.
     */
    private static boolean dispatchForm(Player player, Object form) throws Exception {
        if (senderApiInstance == null || form == null) return false;

        // Primary Geyser 2.x / Floodgate 2.x signature: sendForm(UUID, Form)
        Method sendByUuid = findMethod(senderApiInstance.getClass(), "sendForm", UUID.class, formClass);
        if (sendByUuid != null) {
            Object result = sendByUuid.invoke(senderApiInstance, player.getUniqueId(), form);
            return !(result instanceof Boolean b) || b;
        }

        // Fallback: sendForm(Player, Form)
        Method sendByPlayer = findMethod(senderApiInstance.getClass(), "sendForm", Player.class, formClass);
        if (sendByPlayer != null) {
            Object result = sendByPlayer.invoke(senderApiInstance, player, form);
            return !(result instanceof Boolean b) || b;
        }

        // Fallback: Form#send(Player)
        Method formSend = findMethod(formClass, "send", Player.class);
        if (formSend != null) {
            formSend.invoke(form, player);
            return true;
        }

        return false;
    }

    /**
     * Converts MiniMessage-formatted strings to legacy {@code §}-formatted text for Bedrock forms.
     */
    private static String toBedrockText(String input) {
        if (input == null || input.isEmpty()) return "";
        if (input.indexOf('<') >= 0 && input.indexOf('>') > input.indexOf('<')) {
            try {
                return LEGACY.serialize(MM.deserialize(input));
            } catch (Exception ignored) {
                return input;
            }
        }
        return input;
    }

    private static Method findMethod(Class<?> clazz, String name, Class<?>... paramTypes) {
        if (clazz == null) return null;
        try {
            return clazz.getMethod(name, paramTypes);
        } catch (NoSuchMethodException e) {
            for (Method m : clazz.getMethods()) {
                if (!m.getName().equals(name)) continue;
                Class<?>[] existing = m.getParameterTypes();
                if (existing.length != paramTypes.length) continue;
                boolean match = true;
                for (int i = 0; i < existing.length; i++) {
                    if (paramTypes[i] == null) continue;
                    if (!existing[i].isAssignableFrom(paramTypes[i]) && !paramTypes[i].isAssignableFrom(existing[i])) {
                        match = false;
                        break;
                    }
                }
                if (match) return m;
            }
            return null;
        }
    }

    private static boolean invokeIfPresent(Object target, String methodName, Class<?> paramType, Object value) {
        Method m = findMethod(target.getClass(), methodName, paramType);
        if (m != null) {
            try {
                m.invoke(target, value);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
        return false;
    }

    private static <T> void safeAccept(Consumer<T> consumer, T value) {
        if (consumer == null) return;
        try {
            consumer.accept(value);
        } catch (Throwable ignored) {
        }
    }

    private static void safeAcceptInt(IntConsumer consumer, int value) {
        if (consumer == null) return;
        try {
            consumer.accept(value);
        } catch (Throwable ignored) {
        }
    }
}
