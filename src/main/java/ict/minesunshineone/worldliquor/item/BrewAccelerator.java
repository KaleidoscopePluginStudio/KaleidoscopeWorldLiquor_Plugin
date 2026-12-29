package ict.minesunshineone.worldliquor.item;

import net.kaleidoscope.lib.recipe.ItemPolicy;

import ict.minesunshineone.worldliquor.effect.WorldLiquorEffectBridge;
import ict.minesunshineone.worldliquor.plugin.KaleidoscopeWorldLiquorPlugin;
import ict.minesunshineone.tavern.block.behavior.BarrelBehavior;
import ict.minesunshineone.tavern.block.entity.BarrelController;
import net.momirealms.craftengine.bukkit.api.BukkitAdaptor;
import net.momirealms.craftengine.bukkit.api.CraftEngineBlocks;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

/** The native book remains intact; the native item cooldown group owns the delay. */
public final class BrewAccelerator implements Listener {
    public static final String ID="kaleidoscope_world_liquor:brew_accelerator";
    private final KaleidoscopeWorldLiquorPlugin plugin;
    private volatile Enchantment enchantment;
    private static final int DEFAULT_COOLDOWN = 2400;
    private volatile int cooldownTicks = DEFAULT_COOLDOWN;

    public void reloadConfig() {
        try {
            cooldownTicks = readCooldown(plugin.getConfig());
        } catch (IllegalArgumentException error) {
            plugin.getLogger().warning("config.yml: " + error.getMessage() + "，保留上次设置");
        }
    }

    static int readCooldown(ConfigurationSection config) {
        Object raw = config.get("brew-accelerator.cooldown-ticks", DEFAULT_COOLDOWN);
        if ((config.get("brew-accelerator") == null || config.isConfigurationSection("brew-accelerator"))
                && raw instanceof Integer ticks && ticks >= 0 && ticks <= 53_568_000) return ticks;
        throw new IllegalArgumentException("brew-accelerator.cooldown-ticks 必须为 0–53568000 的整数");
    }

    public BrewAccelerator(KaleidoscopeWorldLiquorPlugin plugin) {this.plugin=plugin;bind();plugin.getServer().getPluginManager().registerEvents(this,plugin);}
    private void bind() {enchantment=RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(Key.key(ID));}
    @EventHandler(priority=EventPriority.MONITOR) public void reload(ServerResourcesReloadedEvent event) {bind();}
    public boolean ready() {return enchantment!=null;}
    public boolean matches(ItemStack item) {
        Enchantment current=enchantment;
        return current!=null && item!=null && item.getType()==Material.ENCHANTED_BOOK && item.getItemMeta() instanceof EnchantmentStorageMeta meta && meta.getStoredEnchantLevel(current)>0;
    }
    private boolean enabled() {
        return plugin.isEnabled() && plugin.features().enabled("enchantment:" + ID) && plugin.features().enabled("brew-accelerator-book");
    }
    private boolean cooling(Player player,ItemStack book) {
        if(!WorldLiquorEffectBridge.INSTANCE.hasItemCooldown(player,book)) return false;
        player.sendActionBar(Component.translatable("message.kaleidoscope_world_liquor.brew_accelerator.cooldown",Component.text(WorldLiquorEffectBridge.INSTANCE.getItemCooldown(player,book)/20)));
        return true;
    }
    @EventHandler(priority=EventPriority.LOWEST)
    public void cooldown(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || event.getClickedBlock() == null || event.getMaterial() != Material.ENCHANTED_BOOK) return;
        Player player=event.getPlayer();ItemStack book=event.getItem();
        if (!Bukkit.isOwnedByCurrentRegion(player) || !enabled() || !matches(book) || !ItemPolicy.special(book)) return;
        if(!BarrelBehavior.isBarrel(CraftEngineBlocks.getCustomBlockState(event.getClickedBlock()))) return;
        var actor=BukkitAdaptor.adapt(player);
        if(actor==null || actor.isFakePlayer()) return;
        if(cooling(player,book)) {event.setUseInteractedBlock(Event.Result.DENY);event.setUseItemInHand(Event.Result.DENY);}
    }
    public boolean use(Player player,BarrelController barrel,Location clicked) {
        if(!enabled() || !Bukkit.isOwnedByCurrentRegion(player)) return false;
        ItemStack book=player.getInventory().getItemInMainHand();if(!matches(book)||!ItemPolicy.special(book)) return false;
        var actor=BukkitAdaptor.adapt(player);if(actor==null || actor.isFakePlayer()) return false;
        if(cooling(player,book)) return true;
        var result=barrel.accelerate();
        if(result!=BarrelController.Acceleration.APPLIED) {
            player.sendActionBar(Component.translatable("message.kaleidoscope_world_liquor.brew_accelerator."+(result==BarrelController.Acceleration.MAXIMUM?"max_level":"not_brewing")));return true;
        }
        int ticks = cooldownTicks;
        if (ticks > 0) WorldLiquorEffectBridge.INSTANCE.setItemCooldown(player, book, ticks);
        player.getWorld().playSound(clicked,Sound.BLOCK_ENCHANTMENT_TABLE_USE,SoundCategory.BLOCKS,1,1.2f);
        player.sendActionBar(Component.translatable("message.kaleidoscope_world_liquor.brew_accelerator.success",Component.text(barrel.quality())));return true;
    }
    private boolean blocked(ItemStack left,ItemStack right) {return matches(right) && (left==null || left.getType()!=Material.ENCHANTED_BOOK);}
    @EventHandler(priority=EventPriority.HIGHEST)
    public void anvil(PrepareAnvilEvent event) {if(blocked(event.getInventory().getItem(0),event.getInventory().getItem(1))) event.setResult(null);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void take(InventoryClickEvent event) {
        if(event.getRawSlot()==2 && event.getInventory() instanceof AnvilInventory anvil && blocked(anvil.getItem(0),anvil.getItem(1))) {event.setCancelled(true);anvil.setItem(2,null);}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void drag(InventoryDragEvent event) {
        if(event.getInventory() instanceof AnvilInventory anvil && event.getRawSlots().contains(2)
                && blocked(anvil.getItem(0),anvil.getItem(1))) {event.setCancelled(true);anvil.setItem(2,null);}
    }
}
