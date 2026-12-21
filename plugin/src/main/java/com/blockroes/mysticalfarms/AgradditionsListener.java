package com.blockroes.mysticalfarms;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.potion.PotionEffect;

/**
 * Обработка горения тирового угля в печах и баффов при поедании тировых яблок.
 *
 * <p>Порядок приоритетов в {@link FurnaceBurnEvent}:
 * <ol>
 *   <li>{@code EventPriority.NORMAL} (здесь): задаёт базовое время горения тирового угля (2400..76800 тиков).</li>
 *   <li>{@code EventPriority.HIGH} ({@link EssenceFurnaceListener}): если печь тировая, умножает время горения
 *       на {@code burnTimeMultiplier} печи. Таким образом оба бонуса корректно комбинируются!</li>
 * </ol>
 */
public final class AgradditionsListener implements Listener {

    private final AgradditionsItems items;

    public AgradditionsListener(AgradditionsItems items) {
        this.items = items;
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onFurnaceBurn(FurnaceBurnEvent event) {
        String tier = items.coalTier(event.getFuel());
        if (tier == null) {
            return;
        }
        AgradditionsItems.CoalDef def = items.getCoal(tier);
        if (def != null) {
            event.setBurnTime(def.burnTicks());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        String tier = items.appleTier(event.getItem());
        if (tier == null) {
            return;
        }
        AgradditionsItems.AppleDef def = items.getApple(tier);
        if (def == null) {
            return;
        }
        Player player = event.getPlayer();
        int addTicks = items.appleDurationSeconds() * 20;
        for (AgradditionsItems.EffectInfo info : def.effects()) {
            PotionEffect current = player.getPotionEffect(info.type());
            int prevTicks = (current != null && current.getDuration() > 0) ? current.getDuration() : 0;
            player.addPotionEffect(new PotionEffect(info.type(), prevTicks + addTicks, 1, false, true, true));
        }
    }
}
