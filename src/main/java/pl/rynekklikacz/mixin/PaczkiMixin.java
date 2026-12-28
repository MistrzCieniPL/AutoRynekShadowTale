package pl.rynekklikacz.mixin;

import net.minecraft.network.packet.s2c.play.InventoryS2CPacket;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.OpenScreenS2CPacket;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.rynekklikacz.Klikacz;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;

@Mixin({ClientPlayNetworkHandler.class})
public class PaczkiMixin {
   @Inject(
      method = {"onInventory"},
      at = {@At("RETURN")}
   )
   private void rynekklikacz$inventory(InventoryS2CPacket packet, CallbackInfo ci) {
      Klikacz.aktualizacja(true);
   }

   @Inject(
      method = {"onScreenHandlerSlotUpdate"},
      at = {@At("RETURN")}
   )
   private void rynekklikacz$slot(ScreenHandlerSlotUpdateS2CPacket packet, CallbackInfo ci) {
      Klikacz.aktualizacja(true);
   }

   @Inject(
      method = {"onOpenScreen"},
      at = {@At("RETURN")}
   )
   private void rynekklikacz$open(OpenScreenS2CPacket packet, CallbackInfo ci) {
      Klikacz.aktualizacja(false);
   }

   @Inject(method = "onTitle", at = @At("RETURN"))
   private void rynekklikacz$onTitle(TitleS2CPacket packet, CallbackInfo ci) {
      pl.rynekklikacz.Sprzedaze.komunikat(packet.text(), true);
      pl.rynekklikacz.Snajper.czat(packet.text());
      pl.rynekklikacz.Limit.czat(packet.text());
   }

   @Inject(method = "onSubtitle", at = @At("RETURN"))
   private void rynekklikacz$onSubtitle(SubtitleS2CPacket packet, CallbackInfo ci) {
      pl.rynekklikacz.Sprzedaze.komunikat(packet.text(), true);
      pl.rynekklikacz.Snajper.czat(packet.text());
      pl.rynekklikacz.Limit.czat(packet.text());
   }
}
