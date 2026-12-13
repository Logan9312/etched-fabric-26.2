package gg.moonflower.etched.core.registry;

import gg.moonflower.etched.common.component.DiscAppearanceComponent;
import gg.moonflower.etched.common.component.MusicLabelComponent;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.common.item.MinecartJukeboxItem;
import gg.moonflower.etched.common.item.MusicLabelItem;
import gg.moonflower.etched.core.Etched;
import net.minecraft.world.item.Item;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public class EtchedItems {

    public static final DeferredRegister.Items REGISTRY = DeferredRegister.createItems(Etched.MOD_ID);

    public static final DeferredItem<MusicLabelItem> MUSIC_LABEL = REGISTRY.register("music_label", () -> new MusicLabelItem(properties("music_label").component(EtchedComponents.MUSIC_LABEL.get(), MusicLabelComponent.DEFAULT)));
    public static final DeferredItem<Item> BLANK_MUSIC_DISC = REGISTRY.register("blank_music_disc", () -> new Item(properties("blank_music_disc")));
    public static final DeferredItem<Item> ETCHED_MUSIC_DISC = REGISTRY.register("etched_music_disc", () -> new Item(properties("etched_music_disc").component(EtchedComponents.DISC_APPEARANCE.get(), DiscAppearanceComponent.DEFAULT).stacksTo(1)));
    public static final DeferredItem<MinecartJukeboxItem> JUKEBOX_MINECART = REGISTRY.register("jukebox_minecart", () -> new MinecartJukeboxItem(properties("jukebox_minecart").stacksTo(1).dispensed(MinecartJukeboxItem.DISPENSE_BEHAVIOR)));
    public static final DeferredItem<BoomboxItem> BOOMBOX = REGISTRY.register("boombox", () -> new BoomboxItem(properties("boombox").stacksTo(1)));
    public static final DeferredItem<AlbumCoverItem> ALBUM_COVER = REGISTRY.register("album_cover", () -> new AlbumCoverItem(properties("album_cover").stacksTo(1)));

    private static Item.Properties properties(String id) {
        return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, Etched.etchedPath(id)));
    }

}
