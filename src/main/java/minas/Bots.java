package minas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static minas.MinasMod.*;

public class Bots {
    private static int ticks, ultimo = -1, fase, espera, slotAntes = -1;
    private static BlockPos atril;
    private static Entity aldeano;
    private static boolean comiendo, caminando, avisada;
    private static Item enMano;
    private static int manoSlot;

    static void tick(Minecraft mc) {
        ticks++;
        var p = mc.player;
        boolean caminar = on("AutoCaminar") && mc.screen == null;
        if (caminar) mc.options.keyUp.setDown(true);
        else if (caminando) mc.options.keyUp.setDown(false);
        caminando = caminar;
        if (on("AutoTrade") && !on("Librero")) comerciar(mc);
        if (on("Librero")) librero(mc);
        else if (fase != 0) { mc.options.keyAttack.setDown(false); fase = 0; }
        comer(mc);
        if (on("AutoPesca")) pescar(mc);
        recargar(mc);
        ItemStack it = p.getMainHandItem();
        boolean poco = on("AvisoHerramienta") && it.isDamageableItem()
                && it.getMaxDamage() - it.getDamageValue() <= ajuste("usos", 30);
        if (poco && !avisada) {
            avisar("§cTu herramienta se va a romper");
            p.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1f, 1f);
        }
        avisada = poco;
    }

    private static void comerciar(Minecraft mc) {
        if (!(mc.screen instanceof MerchantScreen pantalla)) { ultimo = -1; return; }
        if (ticks % ajuste("tradeT", 4) != 0) return;
        var menu = pantalla.getMenu();
        var ofertas = menu.getOffers();
        ItemStack res = menu.getSlot(2).getItem();
        if (!res.isEmpty()) {
            for (int i = 0; i < ofertas.size(); i++)
                if (ItemStack.isSameItemSameComponents(ofertas.get(i).getResult(), res)) { ultimo = i; break; }
            mc.gameMode.handleInventoryMouseClick(menu.containerId, 2, 0, ClickType.QUICK_MOVE, mc.player);
        } else if (ultimo >= 0 && ultimo < ofertas.size() && !ofertas.get(ultimo).isOutOfStock()) {
            menu.setSelectionHint(ultimo);
            menu.tryMoveItems(ultimo);
            mc.getConnection().send(new ServerboundSelectTradePacket(ultimo));
        }
    }

    private static void parar(Minecraft mc, String motivo) {
        mc.options.keyAttack.setDown(false);
        fase = 0;
        if (on("Librero")) cambiar("Librero");
        avisar(motivo);
    }

    // Fases: 1 hablar, 2 leer ofertas, 3 romper atril, 4 esperar, 5 ponerlo
    private static void librero(Minecraft mc) {
        var p = mc.player;
        if (espera > 0) { espera--; return; }
        if (fase == 0) {
            if (mc.screen != null) return;
            if (!(mc.hitResult instanceof BlockHitResult h) || !mc.level.getBlockState(h.getBlockPos()).is(Blocks.LECTERN)) {
                parar(mc, "Mira el atril y vuelve a activar Librero");
                return;
            }
            atril = h.getBlockPos();
            aldeano = null;
            for (Entity e : mc.level.entitiesForRendering())
                if (e.getType() == EntityType.VILLAGER && e.distanceTo(p) < 4
                        && (aldeano == null || e.distanceTo(p) < aldeano.distanceTo(p))) aldeano = e;
            if (aldeano == null) { parar(mc, "No hay un aldeano cerca"); return; }
            fase = 1;
        } else if (p.distanceToSqr(Vec3.atCenterOf(atril)) > 20 || !aldeano.isAlive()) {
            parar(mc, "Librero detenido");
        } else if (fase == 1) {
            mc.gameMode.interact(p, aldeano, InteractionHand.MAIN_HAND);
            fase = 2;
            espera = 20;
        } else if (fase == 2) {
            if (mc.screen instanceof MerchantScreen m) {
                for (var oferta : m.getMenu().getOffers()) {
                    var libro = oferta.getResult().get(DataComponents.STORED_ENCHANTMENTS);
                    if (libro == null) continue;
                    for (var e : libro.entrySet()) {
                        String nombre = e.getKey().unwrapKey().map(k -> k.identifier().getPath()).orElse("");
                        if (nombre.equals(Textos.LIBROS[ajuste("libro", 0)])
                                && (ajuste("maximo", 1) == 0 || e.getIntValue() >= e.getKey().value().getMaxLevel())) {
                            p.playSound(SoundEvents.PLAYER_LEVELUP, 1f, 1f);
                            parar(mc, "§aLibro encontrado: " + nombre + " " + e.getIntValue());
                            return;
                        }
                    }
                }
                p.closeContainer();
            }
            fase = 3;
            espera = 5;
        } else if (fase == 3) {
            if (mc.level.getBlockState(atril).is(Blocks.LECTERN)) {
                mc.options.keyAttack.setDown(true);
            } else {
                mc.options.keyAttack.setDown(false);
                fase = 4;
                espera = 30;
            }
        } else if (fase == 4) {
            int slot = buscar(mc, Items.LECTERN);
            if (slot < 0) { parar(mc, "Te falta un atril en la barra"); return; }
            p.getInventory().setSelectedSlot(slot);
            fase = 5;
            espera = 2;
        } else {
            BlockPos abajo = atril.below();
            mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(abajo).add(0, 0.5, 0), Direction.UP, abajo, false));
            fase = 1;
            espera = 40;
        }
    }

    private static int buscar(Minecraft mc, Item item) {
        for (int i = 0; i < 9; i++) if (mc.player.getInventory().getItem(i).is(item)) return i;
        return -1;
    }

    private static void comer(Minecraft mc) {
        var inv = mc.player.getInventory();
        if (on("AutoComer") && mc.screen == null && mc.player.getFoodData().getFoodLevel() <= ajuste("hambre", 14)) {
            for (int i = 0; i < 9; i++) {
                if (!inv.getItem(i).has(DataComponents.FOOD)) continue;
                if (!comiendo) slotAntes = inv.getSelectedSlot();
                inv.setSelectedSlot(i);
                mc.options.keyUse.setDown(true);
                comiendo = true;
                return;
            }
        }
        if (comiendo) {
            mc.options.keyUse.setDown(false);
            inv.setSelectedSlot(slotAntes);
            comiendo = false;
        }
    }

    private static int lanzar;

    private static void pescar(Minecraft mc) {
        var p = mc.player;
        if (lanzar > 0) {
            if (--lanzar == 0) mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
        } else if (p.fishing != null && p.fishing.isInWater() && p.fishing.getDeltaMovement().y < -0.2) {
            mc.gameMode.useItem(p, InteractionHand.MAIN_HAND);
            lanzar = 20;
        }
    }

    private static void recargar(Minecraft mc) {
        var p = mc.player;
        var inv = p.getInventory();
        int s = inv.getSelectedSlot();
        ItemStack it = inv.getItem(s);
        if (on("Recargar") && mc.screen == null && it.isEmpty() && enMano != null && s == manoSlot) {
            for (int i = 9; i < 36; i++) {
                if (!inv.getItem(i).is(enMano)) continue;
                mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, i, s, ClickType.SWAP, p);
                break;
            }
        }
        enMano = it.isEmpty() ? null : it.getItem();
        manoSlot = s;
    }
}
