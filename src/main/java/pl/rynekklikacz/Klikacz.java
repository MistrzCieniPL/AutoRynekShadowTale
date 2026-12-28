package pl.rynekklikacz;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.concurrent.locks.LockSupport;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;

public final class Klikacz {
   private static final long SPOKOJ = 3L;
   private static volatile Thread watek;
   private static volatile int kliki;
   private static volatile int cykle;
   private static volatile int etap;
   private static volatile int lewe;
   private static volatile int prawe;
   private static volatile long czasCyklu;
   private static long startCyklu;
   private static volatile boolean wToku;
   private static volatile long wyslano;
   private static volatile long ostatnia;
   private static volatile int aktualizacje;
   private static volatile boolean zmiana;
   private static int syncPrzy;
   private static long podpisPrzy;
   private static int cykleOkno;
   private static long oknoOd;
   private static volatile int naSekunde;
   private static volatile long odstep = 15L;
   private static volatile long ping = 120L;

   private Klikacz() {
   }

   public static boolean dziala() {
      return watek != null;
   }

   public static int kliki() {
      return kliki;
   }

   public static int cykle() {
      return cykle;
   }

   public static int naSekunde() {
      return naSekunde;
   }

   public static boolean rynek(Screen s) {
      return s instanceof HandledScreen && s.getTitle().getString().contains("Rynek");
   }

   public static void aktualizacja(boolean zawartosc) {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.isOnThread()) {
         ostatnia = System.currentTimeMillis();
         aktualizacje++;
         Skanowanie.aktualizacja(mc, zawartosc);
         if (zawartosc && etap != 0 && mc.player != null) {
            ScreenHandler h = mc.player.currentScreenHandler;
            if (h.syncId != syncPrzy || podpis(h) != podpisPrzy) {
               zmiana = true;
            }
         }
      }
   }

   public static int lewe() {
      return lewe;
   }

   public static int prawe() {
      return prawe;
   }

   public static long czasCyklu() {
      return czasCyklu;
   }

   static long limit() {
      return Math.max(120L, ping * 3L);
   }

   public static void start() {
      if (watek == null) {
         Skanowanie.stop();
         MinecraftClient mc = MinecraftClient.getInstance();
         kliki = 0;
         cykle = 0;
         lewe = 0;
         prawe = 0;
         etap = 0;
         wToku = false;
         Thread t = new Thread(() -> {
            long bezRynku = 0L;

            while (watek == Thread.currentThread()) {
               long teraz = System.currentTimeMillis();
               if (!rynek(mc.currentScreen)) {
                  if (bezRynku == 0L) {
                     bezRynku = teraz;
                  } else if (teraz - bezRynku > 500L) {
                     etap = 0;
                  }

                  LockSupport.parkNanos(5000000L);
               } else {
                  bezRynku = 0L;
                  boolean gotowe = teraz - wyslano >= odstep && (etap == 0 || zmiana && teraz - ostatnia >= 3L || teraz - wyslano >= limit());
                  if (gotowe && !wToku) {
                     wToku = true;
                     mc.execute(() -> {
                        try {
                           krok(mc);
                        } finally {
                           wToku = false;
                        }
                     });
                  }

                  LockSupport.parkNanos(1000000L);
               }
            }
         }, "RynekKlikacz");
         t.setDaemon(true);
         watek = t;
         t.start();
      }
   }

   private static long podpis(ScreenHandler h) {
      long p = 0L;
      int n = Math.min(h.slots.size(), 54);

      for (int i = 0; i < n; i++) {
         p = p * 31L + ItemStack.hashCode(h.getSlot(i).getStack());
      }

      return p;
   }

   private static void klik(ClientPlayNetworkHandler net, ScreenHandler h, int przycisk) {
      aktualizacje = 0;
      zmiana = false;
      syncPrzy = h.syncId;
      podpisPrzy = podpis(h);
      wyslano = System.currentTimeMillis();
      net.sendPacket(new ClickSlotC2SPacket(h.syncId, h.getRevision(), 0, przycisk, SlotActionType.PICKUP, ItemStack.EMPTY, new Int2ObjectOpenHashMap()));
      kliki++;
   }

   private static void krok(MinecraftClient mc) {
      if (watek != null) {
         ClientPlayerEntity gracz = mc.player;
         ClientPlayNetworkHandler net = mc.getNetworkHandler();
         if (gracz != null && net != null && rynek(mc.currentScreen)) {
            if (!Snajper.zajety() && !Wystawiacz.wTrakcie() && !Sortowanie.naprawia(mc)) {
               ScreenHandler h = gracz.currentScreenHandler;
               if (h.syncId != 0) {
                  long teraz = System.currentTimeMillis();
                  if (etap != 0) {
                     if (zmiana) {
                        ping = (ping * 3L + ostatnia - wyslano) / 4L;
                        odstep = Math.max(0L, odstep - 2L);
                     } else {
                        odstep = Math.min(150L, odstep + 10L);
                     }
                  }

                  if (etap == 1) {
                     klik(net, h, 1);
                     prawe++;
                     etap = 2;
                  } else {
                     if (etap == 2) {
                        czasCyklu = teraz - startCyklu;
                        Skaner.skanuj(mc, true);
                        Snajper.przeglad(mc);
                        cykle++;
                        cykleOkno++;
                        if (teraz - oknoOd >= 1000L) {
                           naSekunde = cykleOkno;
                           cykleOkno = 0;
                           oknoOd = teraz;
                        }

                        if (Snajper.zajety()) {
                           etap = 0;
                           return;
                        }
                     }

                     startCyklu = teraz;
                     klik(net, h, 0);
                     lewe++;
                     etap = 1;
                  }
               }
            } else {
               etap = 0;
            }
         }
      }
   }

   public static void stop() {
      watek = null;
   }
}
