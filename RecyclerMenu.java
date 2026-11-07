package com.rustinv;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class RecyclerMenu extends AbstractContainerMenu {
    private final RecyclerBE be;
    private final ContainerData data;

    public RecyclerMenu(int id, Inventory inv, Container c, ContainerData data, RecyclerBE be) {
        super(BoatRegistry.RECYCLER_MENU.get(), id);
        this.be = be;
        this.data = data;
        for (int i = 0; i < 6; i++) {
            addSlot(new Slot(c, i, 8 + i * 18, 30) {
                @Override
                public boolean mayPlace(ItemStack s) {
                    return RecyclerRecipes.of(s) != null;
                }
            });
        }
        for (int i = 0; i < 6; i++) {
            addSlot(new Slot(c, 6 + i, 8 + i * 18, 66) {
                @Override
                public boolean mayPlace(ItemStack s) {
                    return false;
                }
            });
        }
        for (int r = 0; r < 3; r++)
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(inv, col + r * 9 + 9, 8 + col * 18, 140 + r * 18));
        for (int col = 0; col < 9; col++)
            addSlot(new Slot(inv, col, 8 + col * 18, 198));
        addDataSlots(data);
    }

    public RecyclerMenu(int id, Inventory inv) {
        this(id, inv, new SimpleContainer(12), new SimpleContainerData(2), null);
    }

    public boolean isRunning() {
        return data.get(0) != 0;
    }

    public int progress() {
        return data.get(1);
    }

    @Override
    public boolean clickMenuButton(Player p, int id) {
        if (id == 0 && be != null && !p.level().isClientSide) {
            be.toggle();
            return true;
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int i) {
        Slot slot = slots.get(i);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack st = slot.getItem();
        ItemStack copy = st.copy();
        if (i < 12) {
            if (!moveItemStackTo(st, 12, 48, true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(st, 0, 6, false)) {
            return ItemStack.EMPTY;
        }
        if (st.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player p) {
        return be == null || (!be.isRemoved() && p.distanceToSqr(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + 0.5,
                be.getBlockPos().getZ() + 0.5) < 100);
    }
}
