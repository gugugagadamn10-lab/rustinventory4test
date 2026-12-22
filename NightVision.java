package com.rustinv;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.lwjgl.glfw.GLFW;

/**
 * Night vision goggles (item "pnv", HEAD slot). N (a key of the controls) switches them on while they are worn: the
 * server then keeps the night vision effect on the player and the client draws the green picture. Worn but switched off
 * they only narrow the view to a round lens. Taking them off switches them off.
 */
@Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class NightVision {
    private static final String PROTOCOL = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(RustInventoryMod.MODID, "nvg"), () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static final String KEY = "rustinv_nvg";

    /** client to server: N was pressed */
    public record Toggle() {
    }

    /** server to client: the goggles are on / off */
    public record State(boolean on) {
    }

    private NightVision() {
    }

    public static void init() {
        CH.registerMessage(0, Toggle.class, (m, b) -> {
        }, b -> new Toggle(), (m, ctx) -> {
            ServerPlayer p = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (p != null) {
                    toggle(p);
                }
            });
            ctx.get().setPacketHandled(true);
        });
        CH.registerMessage(1, State.class, (m, b) -> b.writeBoolean(m.on()), b -> new State(b.readBoolean()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Client.set(m.on())));
                    ctx.get().setPacketHandled(true);
                });
    }

    /** are the goggles in the head slot of this player (the same check on the server and on the client) */
    public static boolean wearing(Player p) {
        var slots = p.inventoryMenu.slots;
        for (int i = 0; i < slots.size(); i++) {
            WearSlot w = WearSlot.byMenuIndex(i);
            if ((w == WearSlot.HEAD || (i >= 5 && i <= 8)) && slots.get(i).getItem().is(RustArmorItems.PNV.get())) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------ server
    private static void set(ServerPlayer p, boolean on) {
        if (on) {
            p.getPersistentData().putBoolean(KEY, true);
        } else {
            p.getPersistentData().remove(KEY);
            p.removeEffect(MobEffects.NIGHT_VISION);
        }
        CH.send(PacketDistributor.PLAYER.with(() -> p), new State(on));
    }

    private static void toggle(ServerPlayer p) {
        if (!wearing(p)) {
            return;
        }
        boolean on = !p.getPersistentData().getBoolean(KEY);
        set(p, on);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.UI_BUTTON_CLICK.get(), SoundSource.PLAYERS,
                0.6F, on ? 1.4F : 0.9F);
        if (on) {
            keep(p);
        }
    }

    private static void keep(ServerPlayer p) {
        // longer than 10 seconds so the vanilla effect never starts to flicker; renewed every second
        p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false, false));
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.tickCount % 20 != 7
                || !p.getPersistentData().getBoolean(KEY)) {
            return;
        }
        if (wearing(p)) {
            keep(p);
        } else {
            set(p, false);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            set(p, false);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            set(p, false);
        }
    }

    // ------------------------------------------------------------------------------------------------ client
    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        public static final KeyMapping KEY_NVG = new KeyMapping("key.rustinventory.nvg", KeyConflictContext.IN_GAME,
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.rustinventory");

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            e.register(KEY_NVG);
        }

        private static void blend() {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        }

        @SubscribeEvent
        public static void overlay(RegisterGuiOverlaysEvent e) {
            e.registerBelow(VanillaGuiOverlay.HOTBAR.id(), "rustinv_nvg", (gui, g, partial, w, h) -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()
                        || !wearing(mc.player)) {
                    return;
                }
                // switched on: the green picture and the grain go UNDER the lens; the lens itself is drawn the same
                // way, with the same numbers, whether the goggles are on or off
                if (Client.on) {
                    g.fill(0, 0, w, h, 0x5500C8A8);
                    Client.noise(mc);
                    // GuiGraphics.fill switches blending OFF when it finishes. Without blending the shader draws every
                    // texel with an alpha above 0 as a solid colour (an opaque grain and a hard-edged lens), so it is
                    // switched on again before every picture drawn after it
                    blend();
                    RenderSystem.setShaderColor(0.75F, 1.0F, 0.9F, 1.0F);
                    g.blit(Client.NOISE, 0, 0, w, h, 0, 0, 128, 128, 128, 128);
                    RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                }
                Client.vignette(mc);
                blend();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                g.blit(Client.VIGNETTE, 0, 0, w, h, 0, 0, 256, 256, 256, 256);
                RenderSystem.disableBlend();
            });
        }
    }

    @Mod.EventBusSubscriber(modid = RustInventoryMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class Client {
        static final ResourceLocation VIGNETTE = new ResourceLocation(RustInventoryMod.MODID, "nvg_vignette");
        static final ResourceLocation NOISE = new ResourceLocation(RustInventoryMod.MODID, "nvg_noise");
        static boolean on;
        private static boolean madeVignette;
        private static NativeImage noiseImg;
        private static DynamicTexture noiseTex;
        private static long noiseAt;

        private Client() {
        }

        static void set(boolean v) {
            on = v;
        }

        /** the round lens: transparent in the middle, black towards the edge and in the corners */
        static void vignette(Minecraft mc) {
            if (madeVignette) {
                return;
            }
            madeVignette = true;
            NativeImage img = new NativeImage(256, 256, false);
            for (int y = 0; y < 256; y++) {
                for (int x = 0; x < 256; x++) {
                    double nx = (x + 0.5D) / 128.0D - 1.0D;
                    double ny = (y + 0.5D) / 128.0D - 1.0D;
                    double r = Math.sqrt(nx * nx + ny * ny);
                    double t = Math.max(0.0D, Math.min(1.0D, (r - 0.8D) / 0.2D));
                    int a = (int) Math.round(255.0D * t * t * (3.0D - 2.0D * t));
                    img.setPixelRGBA(x, y, a << 24);
                }
            }
            mc.getTextureManager().register(VIGNETTE, new DynamicTexture(img));
        }

        /** film grain: a small random picture, renewed about 12 times a second */
        static void noise(Minecraft mc) {
            long now = net.minecraft.Util.getMillis();
            if (noiseTex == null) {
                noiseImg = new NativeImage(128, 128, false);
                noiseTex = new DynamicTexture(noiseImg);
                mc.getTextureManager().register(NOISE, noiseTex);
                noiseAt = 0L;
            }
            if (now - noiseAt < 80L) {
                return;
            }
            noiseAt = now;
            java.util.Random r = new java.util.Random(now);
            for (int y = 0; y < 128; y++) {
                for (int x = 0; x < 128; x++) {
                    // semi-transparent like the lens: nearly clear in the middle, a little denser towards the edge
                    double nx = (x + 0.5D) / 64.0D - 1.0D;
                    double ny = (y + 0.5D) / 64.0D - 1.0D;
                    double t = Math.max(0.0D, Math.min(1.0D, (Math.sqrt(nx * nx + ny * ny) - 0.25D) / 0.75D));
                    int a = (int) Math.round(r.nextInt(36) * (0.25D + 0.75D * t * t * (3.0D - 2.0D * t)));
                    noiseImg.setPixelRGBA(x, y, (a << 24) | 0x00FFFFFF);
                }
            }
            noiseTex.upload();
        }

        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            while (ModBus.KEY_NVG.consumeClick()) {
                if (mc.screen == null && mc.player != null && wearing(mc.player)) {
                    CH.sendToServer(new Toggle());
                }
            }
        }

        @SubscribeEvent
        public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
            on = false;
        }
    }
}
