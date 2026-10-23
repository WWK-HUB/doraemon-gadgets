package dev.xiaoye.doraemon.timecloth;

import dev.xiaoye.doraemon.equipment.GadgetDurability;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Pure previews and single-target changes; never reconstructs stacks, inventories or entities. */
public final class TimeClothChanges {
    public enum Reason { READY, EMPTY, UNSUPPORTED, SELF, LIMIT, DURABILITY, BLOCKED, STALE, WAIT }
    public record ItemChange(Reason reason, int damage, int cost) { public boolean ready() { return reason == Reason.READY; } }
    public record BlockChange(Reason reason, BlockState state, int cost) { public boolean ready() { return reason == Reason.READY; } }
    public static final String BREEDING = "doraemon_gadgets:time_cloth_breeding_wait";

    public static ItemChange item(ItemStack stack, boolean forward) {
        if (stack.isEmpty()) return new ItemChange(Reason.EMPTY, 0, 0);
        if (stack.getItem() instanceof TimeClothItem) return new ItemChange(Reason.SELF, stack.getDamageValue(), 0);
        if (stack.getCount() != 1 || !stack.isDamageableItem() || stack.getMaxDamage() < 2
                || stack.is(TimeClothRules.ITEM_DENY) || !standardDurability(stack))
            return new ItemChange(Reason.UNSUPPORTED, stack.getDamageValue(), 0);
        int max = stack.getMaxDamage(), old = stack.getDamageValue();
        if (old < 0 || old >= max) return new ItemChange(Reason.UNSUPPORTED, old, 0);
        int step = (int) Math.max(1, (max + 3L) / 4);
        int next = forward ? (int) Math.min(max - 1L, old + (long) step) : Math.max(0, old - step);
        return new ItemChange(next == old ? Reason.LIMIT : Reason.READY, next, 8);
    }

    private static boolean standardDurability(ItemStack stack) {
        // These are Forge-added, unobfuscated interface methods. Custom energy/damage systems opt out.
        try {
            Class<?> type = stack.getItem().getClass();
            return type.getMethod("setDamage", ItemStack.class, int.class).getDeclaringClass() == net.minecraftforge.common.extensions.IForgeItem.class
                    && type.getMethod("getDamage", ItemStack.class).getDeclaringClass() == net.minecraftforge.common.extensions.IForgeItem.class;
        } catch (ReflectiveOperationException ignored) { return false; }
    }

    public static BlockChange block(BlockState old, boolean forward) {
        if (old.hasBlockEntity() || old.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.DOUBLE_BLOCK_HALF)
                || old.is(TimeClothRules.BLOCK_DENY)) return new BlockChange(Reason.UNSUPPORTED, old, 0);
        var explicit = TimeClothRules.block(old, forward);
        if (explicit != null) return explicit;
        Block block = old.getBlock();
        if (block instanceof CropBlock crop) {
            int age = crop.getAge(old), next = age + (forward ? 1 : -1);
            if (next < 0 || next > crop.getMaxAge()) return new BlockChange(Reason.LIMIT, old, 1);
            BlockState zero = crop.getStateForAge(0), full = crop.getStateForAge(crop.getMaxAge());
            if (zero.getBlock() != block || full.getBlock() != block) return new BlockChange(Reason.UNSUPPORTED, old, 0);
            var candidates = new java.util.ArrayList<IntegerProperty>();
            for (var property : old.getProperties()) if (property instanceof IntegerProperty ageProperty
                    && zero.getValue(ageProperty) == 0 && full.getValue(ageProperty) == crop.getMaxAge())
                candidates.add(ageProperty);
            if (candidates.size() == 1 && candidates.get(0).getPossibleValues().contains(next))
                return new BlockChange(Reason.READY, old.setValue(candidates.get(0), next), 1);
            return new BlockChange(Reason.UNSUPPORTED, old, 0);
        }
        if (block instanceof NetherWartBlock) {
            int age = old.getValue(NetherWartBlock.AGE), next = age + (forward ? 1 : -1);
            return new BlockChange(next < 0 || next > 3 ? Reason.LIMIT : Reason.READY,
                    next < 0 || next > 3 ? old : old.setValue(NetherWartBlock.AGE, next), 1);
        }
        if (block instanceof WeatheringCopper copper) {
            var next = forward ? copper.getNext(old) : WeatheringCopper.getPrevious(old);
            return new BlockChange(next.isPresent() ? Reason.READY : Reason.LIMIT, next.orElse(old), 2);
        }
        return new BlockChange(Reason.UNSUPPORTED, old, 0);
    }

    public static Reason animal(Animal animal, boolean forward) {
        if (!animal.isAlive() || animal.isRemoved() || animal.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER
                || animal.getType().is(TimeClothRules.ANIMAL_DENY) || !standardAge(animal)) return Reason.UNSUPPORTED;
        if (animal.isPassenger() || animal.isVehicle()) return Reason.BLOCKED;
        if (animal.isBaby() != forward) return Reason.LIMIT;
        if (forward) {
            var size = animal.getDimensions(animal.getPose()).scale(2);
            if (!animal.level().noCollision(animal, size.makeBoundingBox(animal.position()))) return Reason.BLOCKED;
        }
        return Reason.READY;
    }

    private static boolean standardAge(Animal animal) {
        // Growth callbacks can drop items (vanilla turtles), evolve entities, or replace custom data.
        // Accept ordinary inherited age handling; dedicated adapters are required for such callbacks.
        try {
            Class<?> base = net.minecraft.world.entity.AgeableMob.class, type = animal.getClass();
            String get = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(base, "m_146764_").getName();
            String set = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(base, "m_146762_", int.class).getName();
            String boundary = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findMethod(base, "m_30232_").getName();
            if (type.getMethod(get).getDeclaringClass() != base || type.getMethod(set, int.class).getDeclaringClass() != base) return false;
            for (Class<?> current = type; current != null && current != base; current = current.getSuperclass()) {
                try { current.getDeclaredMethod(boundary); return false; } catch (NoSuchMethodException inherited) { }
            }
            return true;
        } catch (ReflectiveOperationException | RuntimeException unsupported) { return false; }
    }

    public static void age(Animal animal, boolean forward) {
        if (animal.level().isClientSide) return;
        var data = animal.getPersistentData();
        if (forward) {
            animal.setAge(Math.max(0, data.getInt(BREEDING)));
            data.remove(BREEDING);
        } else {
            data.putInt(BREEDING, Math.max(data.getInt(BREEDING), Math.max(0, animal.getAge())));
            animal.setAge(-24000);
        }
    }

    public static boolean canPay(ItemStack cloth, net.minecraft.world.entity.player.Player player, int cost) {
        return cloth.getItem() instanceof TimeClothItem && !cloth.isEmpty()
                && cloth.getMaxDamage() - cloth.getDamageValue() >= GadgetDurability.cost(cloth, player, cost);
    }
    private TimeClothChanges() {}
}
