package pl.rynekklikacz;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;

/** Wychodzi z obcych okien, wraca na rynek i co 4 minuty robi krok (anty-AFK). */
public final class Pilnuj {
   private static final long CO_ILE = 240000L;
   private static long ostatniRuch;
   private static long obceOd;
   private static long powrot;
   private static int etap; // 0 nic, 1 do przodu, 2 do tyłu
   private static int ticki;
   private static double x0, z0, lx, lz;
   private static boolean wracaj;

   public static void wyjdz(MinecraftClient mc) {
      if (mc.player != null && mc.currentScreen instanceof HandledScreen) {
         mc.player.closeHandledScreen();
         powrot = System.currentTimeMillis() + 600L;
      }
   }

   /** Stop klikacza: czyści tylko powroty z okien. Anty-AFK działa dalej. */
   public static void stop() {
      powrot = 0;
      obceOd = 0;
   }

   private static void pusc(MinecraftClient mc) {
      mc.options.forwardKey.setPressed(false);
      mc.options.backKey.setPressed(false);
   }

   public static void tick(MinecraftClient mc) {
      if (mc.player == null || mc.getNetworkHandler() == null) {
         if (etap != 0) pusc(mc);
         etap = 0;
         ostatniRuch = 0;
         return;
      }
      long teraz = System.currentTimeMillis();
      // gdy sam się ruszasz, licznik zaczyna się od nowa
      if (ostatniRuch == 0 || etap == 0 && Math.hypot(mc.player.getX() - lx, mc.player.getZ() - lz) > 0.05) {
         ostatniRuch = teraz;
         lx = mc.player.getX();
         lz = mc.player.getZ();
      }

      if (etap != 0) {
         ticki++;
         double droga = Math.hypot(mc.player.getX() - x0, mc.player.getZ() - z0);
         if (etap == 1) {
            mc.options.forwardKey.setPressed(true);
            if (droga >= 0.9 || ticki > 12) {
               mc.options.forwardKey.setPressed(false);
               etap = 2;
               ticki = 0;
            }
         } else if (ticki > 8) {
            mc.options.backKey.setPressed(true);
            if (droga <= 0.15 || ticki > 22) {
               mc.options.backKey.setPressed(false);
               etap = 0;
               ostatniRuch = teraz;
               lx = mc.player.getX();
               lz = mc.player.getZ();
               powrot = wracaj ? teraz + 600L : 0;
            }
         }
         return;
      }

      if (Snajper.zajety() || Wystawiacz.wTrakcie()) return;

      if (Reguly.antyAfk() && teraz - ostatniRuch >= CO_ILE) {
         // zamknij dowolne okno (też menu pauzy po zminimalizowaniu gry), bo inaczej postać stoi
         wracaj = Klikacz.dziala();
         if (mc.currentScreen instanceof HandledScreen) mc.player.closeHandledScreen();
         else if (mc.currentScreen != null) mc.setScreen(null);
         if (mc.currentScreen == null) {
            x0 = mc.player.getX();
            z0 = mc.player.getZ();
            ticki = 0;
            etap = 1;
         }
         return;
      }

      if (!Klikacz.dziala()) return;

      boolean obce = mc.currentScreen instanceof HandledScreen && !Klikacz.rynek(mc.currentScreen)
         && mc.player.currentScreenHandler.syncId != 0 && !Sortowanie.naprawia(mc);
      if (!obce) obceOd = 0;
      else if (obceOd == 0) obceOd = teraz;
      else if (teraz - obceOd > 2500L) {
         obceOd = 0;
         wyjdz(mc);
      }

      if (powrot != 0 && teraz >= powrot) {
         powrot = 0;
         if (mc.currentScreen == null) mc.getNetworkHandler().sendChatCommand("ah");
      }
   }
}
