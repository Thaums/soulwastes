package dev.thaums.soulwastes;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.equipment.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.*;
import java.util.List;

import static dev.thaums.soulwastes.SoulWastes.*;

/** The body has no autonomous goals. The inhabitant is the sole controller. */
final class Draugr extends PathfinderMob {
    // Pilots steer NoAI hosts in blocks per tick, bypassing vanilla navigation.
    static final double PACE = .14;
    static final int SLUMPED=0, INTERRED=1, ACTIVE=2;
    static final String WARD_LOOK="WardRegalia";
    static final int NOBLE=1, MARKSMAN=2, CROWNED=3;
    private static final EntityDataAccessor<Integer> REGALIA = SynchedEntityData.defineId(Draugr.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> POSTURE = SynchedEntityData.defineId(Draugr.class,EntityDataSerializers.INT);
    private static final ArmorMaterial IRON = ArmorMaterials.IRON;
    private static final ArmorMaterial MATERIAL = new ArmorMaterial(IRON.durability(),IRON.defense(),
            IRON.enchantmentValue(),IRON.equipSound(),IRON.toughness(),IRON.knockbackResistance(),
            IRON.repairIngredient(),ResourceKey.create(EquipmentAssets.ROOT_ID,id("draugr")));
    static final Item HELMET=armor("helmet",ArmorType.HELMET);
    static final Item CHEST=armor("chestplate",ArmorType.CHESTPLATE);
    static final Item LEGS=armor("leggings",ArmorType.LEGGINGS);
    static final Item BOOTS=armor("boots",ArmorType.BOOTS);

    private static final List<Item> ARMOR=List.of(HELMET,CHEST,LEGS,BOOTS);

    static void register() { /* Register the equipment before registry freeze. */ }

    private static Item armor(String name,ArmorType type) {
        return item("draugr_"+name,new Item.Properties().humanoidArmor(MATERIAL,type).fireResistant(),Item::new);
    }

    Draugr(EntityType<? extends Draugr> type, Level level) {
        super(type,level);
        setNoAi(true);
        setPersistenceRequired();
        setSilent(true);
        refreshDimensions();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(REGALIA,0);
        builder.define(POSTURE,SLUMPED);
    }

    boolean noble() { return entityData.get(REGALIA)!=0; }
    boolean crowned() { return entityData.get(REGALIA)==CROWNED; }
    boolean marksman() { return entityData.get(REGALIA)==MARKSMAN; }

    int posture() { return entityData.get(POSTURE); }
    void posture(int value) { entityData.set(POSTURE,value); }

    void rest() {
        var state=level().getBlockState(blockPosition());
        if (state.is(SoulBlocks.OPEN) && state.getValue(Sarcophagus.SECTION)==Sarcophagus.Section.HEAD) {
            float yaw=state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING).toYRot();
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
            posture(INTERRED);
        } else posture(SLUMPED);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==POSTURE) refreshDimensions();
    }

    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return switch (posture()) {
            case INTERRED -> EntityDimensions.scalable(.7f,.57f).withEyeHeight(.38f);
            case SLUMPED -> EntityDimensions.scalable(.7f,1.33f).withEyeHeight(1.1f);
            default -> super.getDefaultDimensions(pose).withEyeHeight(1.86f);
        };
    }

    @Override public boolean isPushable() { return posture()==ACTIVE && super.isPushable(); }

    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putInt(WARD_LOOK,entityData.get(REGALIA));
        out.putBoolean("Interred",posture()==INTERRED);
    }

    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        entityData.set(REGALIA,in.getIntOr(WARD_LOOK,0));
        posture(in.getBooleanOr("Interred",false) ? INTERRED : SLUMPED);
        refreshDimensions();
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,
                                                 EntitySpawnReason reason,SpawnGroupData data) {
        var result=super.finalizeSpawn(level,difficulty,reason,data);
        arm(random);
        return result;
    }

    void arm(RandomSource random) {
        arm(random,0);
    }

    void arm(RandomSource random,int regalia) {
        entityData.set(REGALIA,regalia);
        armWeapon(marksman() ? random.nextInt(2) : noble() ? 4 : random.nextInt(10));
        if (noble()) return;
        int roll=random.nextInt(10);
        if (roll<6) return;
        int first=random.nextInt(ARMOR.size());
        equip(first);
        // Pick uniformly from the other three slots, without rerolling.
        if (roll==9) equip((first+1+random.nextInt(ARMOR.size()-1))%ARMOR.size());
    }

    private void equip(int index) {
        var stack=new ItemStack(ARMOR.get(index));
        setItemSlot(stack.get(DataComponents.EQUIPPABLE).slot(),stack);
    }

    void armWeapon(int roll) {
        setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(switch (roll) {
            case 0 -> Items.BOW;
            case 1 -> Items.CROSSBOW;
            case 2,3 -> Items.IRON_AXE;
            default -> noble() ? SoulWastes.CEREMONIAL_SWORD : Items.IRON_SWORD;
        }));
        for (var slot : Possessions.GEAR) setGuaranteedDrop(slot);
        setAttached(SELECTED,0);
        setAttached(CARGO,ItemContainerContents.fromItems(List.of(ItemStack.EMPTY,
                roll<2 ? new ItemStack(Items.ARROW,8) : ItemStack.EMPTY,
                roll<2 ? new ItemStack(noble() ? SoulWastes.CEREMONIAL_SWORD : Items.STONE_SWORD) : ItemStack.EMPTY,
                PotionContents.createItemStack(Items.POTION,Potions.HARMING))));
        refreshDimensions();
    }

    // Exchange individual pieces on an unoccupied body without destroying the body.
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        var gear=stack.get(DataComponents.EQUIPPABLE);
        if (posture()==ACTIVE || gear==null || !ARMOR.contains(stack.getItem()))
            return super.mobInteract(player,hand);
        if (!level().isClientSide()) {
            var old=getItemBySlot(gear.slot());
            setItemSlot(gear.slot(),stack.copyWithCount(1));
            setGuaranteedDrop(gear.slot());
            stack.consume(1,player);
            if (!old.isEmpty() && !player.getInventory().add(old)) Possessions.spill((net.minecraft.server.level.ServerLevel)level(),old,position());
        }
        return InteractionResult.SUCCESS;
    }
}
