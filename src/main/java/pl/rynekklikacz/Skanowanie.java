package pl.rynekklikacz;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.concurrent.locks.LockSupport;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;

public final class Skanowanie {
   private static final int SLOT = 50;
   private static final long SPOKOJ = 3L;
   private static final Pattern STRONA = Pattern.compile("\\((\\d+)\\s*/\\s*(\\d+)\\)");
   private static volatile Thread watek;
   private static volatile boolean wToku;
   private static volatile boolean czeka;
   private static volatile boolean zmiana;
   private static volatile long wyslano;
   private static volatile long ostatnia;
   private static volatile long ping = 120L;
   private static volatile int strona;
   private static volatile int stron;
   private static volatile int odwiedzone;
   private static volatile int pominiete;
   private static volatile int kliki;
   private static volatile String wynik = "";
   private static int syncPrzy;
   private static String tytulPrzy;
   private static long start;

   private Skanowanie() {
   }

   public static boolean dziala() {
      return watek != null;
   }

   public static String status() {
      if (dziala()) {
         long s = Math.max(1L, System.currentTimeMillis() - start);
         return "§bSkanowanie §f" + strona + "/" + (stron > 0 ? stron : "?") + " §8· §7" + String.format("%.1f", odwiedzone * 1000.0 / s) + " str/s";
      } else {
         return wynik;
      }
   }

   public static void start() {
      if (watek == null) {
         Klikacz.stop();
         Snajper.stop();
         Skaner.wyczysc();
         MinecraftClient mc = MinecraftClient.getInstance();
         Sortowanie.start(mc);
         strona = 0;
         stron = 0;
         odwiedzone = 0;
         pominiete = 0;
         kliki = 0;
         czeka = false;
         wToku = false;
         wynik = "";
         start = System.currentTimeMillis();
         Thread t = new Thread(() -> {
            long bezRynku = 0L;

            while (watek == Thread.currentThread()) {
               long teraz = System.currentTimeMillis();
               if (!Klikacz.rynek(mc.currentScreen)) {
                  if (bezRynku == 0L) {
                     bezRynku = teraz;
                  } else if (teraz - bezRynku > 1500L) {
                     zakoncz("§cSkanowanie przerwane · zamknięty rynek");
                  }

                  LockSupport.parkNanos(5000000L);
               } else {
                  bezRynku = 0L;
                  boolean gotowe = !czeka || zmiana && teraz - ostatnia >= 3L || teraz - wyslano >= Math.max(150L, ping * 3L);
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
         }, "RynekKlikacz-skan");
         t.setDaemon(true);
         watek = t;
         t.start();
      }
   }

   static void aktualizacja(MinecraftClient mc, boolean zawartosc) {
      if (czeka && zawartosc && mc.player != null && mc.currentScreen != null) {
         if (mc.player.currentScreenHandler.syncId != syncPrzy || !mc.currentScreen.getTitle().getString().equals(tytulPrzy)) {
            zmiana = true;
         }
      }
   }

   private static void krok(MinecraftClient mc) {
      if (watek != null && mc.player != null && Klikacz.rynek(mc.currentScreen)) {
         ClientPlayNetworkHandler net = mc.getNetworkHandler();
         ScreenHandler h = mc.player.currentScreenHandler;
         if (net != null && h.syncId != 0 && h.slots.size() > 50) {
            if (Sortowanie.naprawia(mc)) {
               czeka = false;
            } else {
               if (czeka && zmiana) {
                  ping = (ping * 3L + ostatnia - wyslano) / 4L;
               }

               String tytul = mc.currentScreen.getTitle().getString();
               Skaner.skanuj(mc, true);
               Matcher m = STRONA.matcher(tytul);
               if (m.find()) {
                  int k = Integer.parseInt(m.group(1));
                  int n = Integer.parseInt(m.group(2));
                  if (k != strona) {
                     if (strona > 0 && k > strona + 1) {
                        pominiete = pominiete + (k - strona - 1);
                     }

                     odwiedzone++;
                  }

                  strona = k;
                  stron = n;
                  if (n > 0 && k >= n) {
                     long s = (System.currentTimeMillis() - start) / 1000L;
                     zakoncz("§aZeskanowano " + n + " stron w " + s + " s" + (pominiete > 0 ? " §8· §cpominięte " + pominiete : ""));
                     return;
                  }
               }

               czeka = true;
               zmiana = false;
               syncPrzy = h.syncId;
               tytulPrzy = tytul;
               wyslano = System.currentTimeMillis();
               net.sendPacket(
                  new ClickSlotC2SPacket(h.syncId, h.getRevision(), 50, 0, SlotActionType.PICKUP, ItemStack.EMPTY, new Int2ObjectOpenHashMap())
               );
               kliki++;
            }
         }
      }
   }

   private static void zakoncz(String w) {
      wynik = w;
      watek = null;
      Skaner.zapisz();
   }

   public static void stop() {
      if (watek != null) {
         zakoncz("§7Skanowanie zatrzymane na " + strona + "/" + (stron > 0 ? stron : "?"));
      }
   }
}
