package com.rustinv;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 5 loot slots (take only) + the player's inventory. */
public class CrateMenu extends AbstractContainerMenu {
    private final LootCrateBE be;

    public CrateMenu(int id, Inventory inv, Container c, LootCrateBE be) {
        super(BoatRegistry.CRATE_MENU.get(), id);
        this.be = be;
        for (int i = 0; i < 5; i++) {
            addSlot(new Slot(c, i, 44 + i * 18, 20) {
                @Override
                public boolean mayPlace(ItemStack s) {
                    return false;
                }
            });
        }
        for (int r = 0; r < 3; r++)
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(inv, col + r * 9 + 9, 8 + col * 18, 84 + r * 18));
        for (int col = 0; col < 9; col++)
            addSlot(new Slot(inv, col, 8 + col * 18, 142));
    }

    public CrateMenu(int id, Inventory inv) {
        this(id, inv, new SimpleContainer(5), null);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int i) {
        Slot slot = slots.get(i);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack st = slot.getItem();
        ItemStack copy = st.copy();
        if (i < 5) {
            if (!moveItemStackTo(st, 5, 41, true)) return ItemStack.EMPTY;
        } else {
            return ItemStack.EMPTY;
        }
        if (st.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player p) {
        if (be == null) return true;
        return !be.isRemoved() && be.getBlockState().getValue(LootCrateBlock.ACTIVE)
                && p.distanceToSqr(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + 0.5, be.getBlockPos().getZ() + 0.5) < 100;
    }
}
