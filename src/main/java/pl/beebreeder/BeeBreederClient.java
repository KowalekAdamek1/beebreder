package pl.beebreeder;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BeeBreederClient implements ClientModInitializer {

    // ===== USTAWIENIA (zmieniaj wedle uznania) =====
    private static final double RANGE = 4.5;       // zasieg interakcji w blokach
    private static final int DELAY_TICKS = 10;     // co ile tickow proba (20 ticków = 1 s)
    private static final int RETRY_TICKS = 60;     // przerwa przed ponowna proba na tej samej pszczole
    // ================================================

    private static boolean enabled = false;
    private static int cooldown = 0;
    private static KeyMapping toggleKey;
    private static final Map<Integer, Integer> lastTry = new HashMap<>();

    @Override
    public void onInitializeClient() {
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.beebreeder.toggle",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_J,
                KeyMapping.Category.MISC
        ));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            lastTry.clear();
            if (mc.player != null) {
                mc.player.displayClientMessage(
                        Component.literal("[BeeBreeder] " + (enabled ? "WLACZONY" : "WYLACZONY")), true);
            }
        }
        if (!enabled || mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (mc.screen != null) return;
        if (cooldown-- > 0) return;
        cooldown = DELAY_TICKS;

        final int now = mc.player.tickCount;

        // dorosle pszczoly gotowe do rozmnozenia (getAge()==0 -> dorosla i bez cooldownu; male maja < 0)
        List<AgeableMob> bees = mc.level.getEntitiesOfClass(
                AgeableMob.class,
                mc.player.getBoundingBox().inflate(RANGE),
                m -> m.getType() == EntityType.BEE
                        && m.isAlive()
                        && !m.isBaby()
                        && m.getAge() == 0
                        && mc.player.distanceToSqr(m) <= RANGE * RANGE
                        && now - lastTry.getOrDefault(m.getId(), -RETRY_TICKS) >= RETRY_TICKS);
        if (bees.isEmpty()) return;

        int slot = findFlowerSlot(mc);
        if (slot < 0) return;

        AgeableMob target = bees.stream()
                .min(Comparator.comparingDouble(b -> mc.player.distanceToSqr(b)))
                .get();
        lastTry.put(target.getId(), now);

        Inventory inv = mc.player.getInventory();
        int prev = inv.getSelectedSlot();
        inv.setSelectedSlot(slot);
        mc.gameMode.interact(mc.player, target, InteractionHand.MAIN_HAND);
        mc.player.swing(InteractionHand.MAIN_HAND);
        inv.setSelectedSlot(prev);
    }

    // kwiaty (maki, mlecze...) i wysokie kwiaty (roze/rose bush, bez, piwonia, slonecznik) z hotbara
    private static int findFlowerSlot(Minecraft mc) {
        Inventory inv = mc.player.getInventory();
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.is(ItemTags.FLOWERS)) return i;
        }
        return -1;
    }
}
