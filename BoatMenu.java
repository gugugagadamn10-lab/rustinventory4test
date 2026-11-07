package com.rustinv;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class BoatMenu extends AbstractContainerMenu {
    public final RustBoat boat;

    public BoatMenu(int id, Inventory inv, RustBoat boat) {
        super(BoatRegistry.BOAT_MENU.get(), id);
        this.boat = boat;
        Container c = boat != null ? boat.fuel : new SimpleContainer(1);
        addSlot(new Slot(c, 0, 44, 36) {
            @Override
            public boolean mayPlace(ItemStack s) {
                return s.is(Items.MAGMA_CREAM);
            }
        });
        for (int r = 0; r < 3; r++)
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(inv, col + r * 9 + 9, 8 + col * 18, 84 + r * 18));
        for (int col = 0; col < 9; col++)
            addSlot(new Slot(inv, col, 8 + col * 18, 142));
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == 0 && boat != null && !player.level().isClientSide) {
            boat.toggleEngine();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int i) {
        Slot slot = slots.get(i);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack st = slot.getItem();
        ItemStack copy = st.copy();
        if (i == 0) {
            if (!moveItemStackTo(st, 1, 37, true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(st, 0, 1, false)) {
            return ItemStack.EMPTY;
        }
        if (st.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return boat != null && boat.isAlive() && player.distanceToSqr(boat) < 64;
    }
}
