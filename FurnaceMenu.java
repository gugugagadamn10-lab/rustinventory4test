package com.rustinv;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Menu of the furnace. Slots 0..7 are the furnace (see FurnaceLogic), then your 36 inventory slots.
 * The positions are not used: the screen lays the slots out itself.
 */
public class FurnaceMenu extends AbstractContainerMenu {
    /** synced numbers: 0 = burning (0 / 1), 1..3 = progress of the ore slots (ticks), 4 = fuel burning left */
    public static final int DATA_COUNT = 5;
    public static final int INV_START = FurnaceLogic.SLOTS;

    private final Container furnace;
    private final ContainerData data;
    private final BuildPieceEntity ent;

    /** client side (the menu type) */
    public FurnaceMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, FurnaceLogic.newContainer(), new SimpleContainerData(DATA_COUNT), null);
    }

    /** server side */
    public FurnaceMenu(int id, Inventory inv, BuildPieceEntity e) {
        this(id, inv, e.furnace(), new Data(e), e);
    }

    private FurnaceMenu(int id, Inventory inv, Container furnace, ContainerData data, BuildPieceEntity ent) {
        super(BuildSystem.FURNACE_MENU.get(), id);
        checkContainerSize(furnace, FurnaceLogic.SLOTS);
        checkContainerDataCount(data, DATA_COUNT);
        this.furnace = furnace;
        this.data = data;
        this.ent = ent;
        this.addSlot(new In(furnace, FurnaceLogic.FUEL, true));
        this.addSlot(new Out(furnace, FurnaceLogic.CHARCOAL));
        for (int i = 0; i < FurnaceLogic.LANES; i++) {
            this.addSlot(new In(furnace, FurnaceLogic.ORE + i, false));
        }
        for (int i = 0; i < FurnaceLogic.LANES; i++) {
            this.addSlot(new Out(furnace, FurnaceLogic.OUT + i));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inv, 9 + col + row * 9, 0, 0));
            }
        }
        for (int i = 0; i < 9; i++) {
            this.addSlot(new Slot(inv, i, 0, 0));
        }
        this.addDataSlots(data);
    }

    public boolean burning() {
        return this.data.get(0) != 0;
    }

    /** progress of ore slot i, 0.0 .. 1.0 */
    public float progress(int i) {
        return Math.min(1.0F, this.data.get(1 + i) / (float) FurnaceLogic.SMELT_TICKS);
    }

    @Override
    public boolean clickMenuButton(Player p, int id) {
        if (id == 0 && this.ent != null && !this.ent.isRemoved()) {
            this.ent.setFurnaceOn(!this.ent.furnaceOn());
            return true;
        }
        return false;
    }

    @Override
    public boolean stillValid(Player p) {
        return this.ent == null || (!this.ent.isRemoved() && p.distanceToSqr(this.ent) < 64.0D);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack st = slot.getItem();
        ItemStack copy = st.copy();
        if (index < INV_START) {
            // out of the furnace into your inventory
            if (!this.moveItemStackTo(st, INV_START, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (FurnaceLogic.isFuel(st)) {
            if (!this.moveItemStackTo(st, FurnaceLogic.FUEL, FurnaceLogic.FUEL + 1, false)) {
                return ItemStack.EMPTY;
            }
        } else if (FurnaceLogic.isOre(st)) {
            if (!this.spreadOre(st)) {
                return ItemStack.EMPTY;
            }
        } else {
            return ItemStack.EMPTY;
        }
        if (st.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (st.getCount() == copy.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(p, st);
        return copy;
    }

    /**
     * Ore that goes in with shift click / hover is shared evenly between the ore slots (all of them work at once).
     * To use only one slot, put the ore into it by hand.
     */
    private boolean spreadOre(ItemStack st) {
        int before = st.getCount();
        while (!st.isEmpty()) {
            Slot best = null;
            for (int i = 0; i < FurnaceLogic.LANES; i++) {
                Slot s = this.slots.get(FurnaceLogic.ORE + i);
                ItemStack in = s.getItem();
                boolean ok = in.isEmpty() || ItemStack.isSameItemSameTags(in, st);
                if (!ok || in.getCount() >= Math.min(s.getMaxStackSize(), st.getMaxStackSize())) {
                    continue;
                }
                if (best == null || in.getCount() < best.getItem().getCount()) {
                    best = s;
                }
            }
            if (best == null) {
                break;
            }
            ItemStack in = best.getItem();
            if (in.isEmpty()) {
                ItemStack one = st.copy();
                one.setCount(1);
                best.set(one);
            } else {
                in.grow(1);
                best.setChanged();
            }
            st.shrink(1);
        }
        return st.getCount() != before;
    }

    /** a slot that takes only some items (fuel or ore) */
    private static final class In extends Slot {
        private final boolean fuel;

        In(Container c, int i, boolean fuel) {
            super(c, i, 0, 0);
            this.fuel = fuel;
        }

        @Override
        public boolean mayPlace(ItemStack s) {
            return this.fuel ? FurnaceLogic.isFuel(s) : FurnaceLogic.isOre(s);
        }
    }

    /** results and charcoal: you only take from them */
    private static final class Out extends Slot {
        Out(Container c, int i) {
            super(c, i, 0, 0);
        }

        @Override
        public boolean mayPlace(ItemStack s) {
            return false;
        }
    }

    /** the numbers the screen shows, read from the furnace */
    private static final class Data implements ContainerData {
        private final BuildPieceEntity e;

        Data(BuildPieceEntity e) {
            this.e = e;
        }

        @Override
        public int get(int i) {
            if (i == 0) {
                return this.e.furnaceOn() ? 1 : 0;
            }
            if (i >= 1 && i <= FurnaceLogic.LANES) {
                return this.e.furnaceProgress()[i - 1];
            }
            return this.e.furnaceBurn();
        }

        @Override
        public void set(int i, int v) {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    }
}
