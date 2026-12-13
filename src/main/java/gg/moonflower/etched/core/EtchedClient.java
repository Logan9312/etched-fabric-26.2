package gg.moonflower.etched.core;

import gg.moonflower.etched.client.screen.AlbumCoverScreen;
import gg.moonflower.etched.client.screen.AlbumJukeboxScreen;
import gg.moonflower.etched.client.screen.BoomboxScreen;
import gg.moonflower.etched.client.screen.EtchingScreen;
import gg.moonflower.etched.client.screen.RadioScreen;
import gg.moonflower.etched.core.registry.EtchedMenus;
import gg.moonflower.etched.common.network.EtchedMessages;
import gg.moonflower.etched.client.render.JukeboxMinecartRenderer;
import gg.moonflower.etched.client.render.item.DiscAppearanceTint;
import gg.moonflower.etched.client.render.item.DiscPatternProperty;
import gg.moonflower.etched.client.render.item.MusicLabelTint;
import gg.moonflower.etched.client.render.item.AlbumCoverItemRenderer;
import gg.moonflower.etched.client.render.item.AlbumCoverSpecialRenderer;
import gg.moonflower.etched.core.registry.EtchedEntities;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;

public final class EtchedClient {
    private static boolean initialized;

    private EtchedClient() {
    }

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        // Minecraft 26.4 moved these client ID mappers into built-in client registries.
        // Fabric keeps them unfrozen until client entrypoints have run.
        Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, Etched.etchedPath("disc_appearance"), DiscAppearanceTint.MAP_CODEC);
        Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, Etched.etchedPath("music_label"), MusicLabelTint.MAP_CODEC);
        Registry.register(BuiltInClientRegistries.SELECT_ITEM_MODEL_PROPERTY_TYPE, Etched.etchedPath("disc_pattern"), DiscPatternProperty.TYPE);
        Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, AlbumCoverSpecialRenderer.TYPE_ID, AlbumCoverSpecialRenderer.Unbaked.MAP_CODEC);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            AlbumCoverSpecialRenderer.INSTANCE.close();
            Etched.CLIENT_SERVER_CONFIG.copyFrom(Etched.SERVER_CONFIG);
        });
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public Identifier getFabricId() {
                return Etched.etchedPath("album_cover_renderer");
            }

            @Override
            public void onResourceManagerReload(ResourceManager resourceManager) {
                AlbumCoverSpecialRenderer.INSTANCE.close();
                AlbumCoverItemRenderer.clearOverlay();
            }
        });

        EtchedMessages.initClient();
        EtchedClientEvents.initialize();
        Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(EtchedEntities.JUKEBOX_MINECART.get()), (EntityRendererProvider<AbstractMinecart>) JukeboxMinecartRenderer::new);

        registerScreen(EtchedMenus.ETCHING_MENU.get(), EtchingScreen::new);
        registerScreen(EtchedMenus.ALBUM_JUKEBOX_MENU.get(), AlbumJukeboxScreen::new);
        registerScreen(EtchedMenus.BOOMBOX_MENU.get(), BoomboxScreen::new);
        registerScreen(EtchedMenus.ALBUM_COVER_MENU.get(), AlbumCoverScreen::new);
        registerScreen(EtchedMenus.RADIO_MENU.get(), RadioScreen::new);
    }

    private static <M extends AbstractContainerMenu, U extends Screen & MenuAccess<M>> void registerScreen(MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> factory) {
        Registry.register(BuiltInClientRegistries.MENU_SCREEN, ResourceKey.create(ClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(type)), factory);
    }
}
