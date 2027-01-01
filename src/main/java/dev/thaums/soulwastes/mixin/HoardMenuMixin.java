package dev.thaums.soulwastes.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.thaums.soulwastes.NobleRipper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/** Observe the server's actual transfer, including shift-clicks, hotbar
 * swaps and double-click collection. Opening or depositing is harmless. */
@Mixin(AbstractContainerMenu.class)
abstract class HoardMenuMixin {
    @WrapMethod(method="clicked")
    private void soulwastes$watchLoot(int slot,int button,ContainerInput input,Player user,Operation<Void> click) {
        if (!(user instanceof ServerPlayer player) || !((Object)this instanceof ChestMenu menu)
                || !NobleRipper.guarded(menu.getContainer())) {
            click.call(slot,button,input,user);
            return;
        }
        var chest=menu.getContainer();
        boolean collect=input==ContainerInput.PICKUP_ALL;
        if (!collect && (slot<0 || slot>=chest.getContainerSize())) {
            click.call(slot,button,input,user);
            return;
        }
        int first=collect ? 0 : slot;
        var before=new ItemStack[collect ? chest.getContainerSize() : 1];
        for (int i=0;i<before.length;i++) before[i]=chest.getItem(first+i).copy();
        click.call(slot,button,input,user);
        for (int i=0;i<before.length;i++) {
            var after=chest.getItem(first+i);
            if (before[i].isEmpty() || after.getCount()>=before[i].getCount()
                    && ItemStack.isSameItemSameComponents(before[i],after)) continue;
            NobleRipper.theft(player,player.blockPosition());
            break;
        }
    }
}
