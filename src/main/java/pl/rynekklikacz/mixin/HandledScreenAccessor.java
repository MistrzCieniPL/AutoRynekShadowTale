package pl.rynekklikacz.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({HandledScreen.class})
public interface HandledScreenAccessor {
   @Accessor("x")
   int rynekklikacz$getX();

   @Accessor("y")
   int rynekklikacz$getY();
}
