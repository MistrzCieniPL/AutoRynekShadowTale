package pl.rynekklikacz;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.network.packet.c2s.play.UpdateSelectedSlotC2SPacket;
import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundEvents;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import pl.rynekklikacz.gui.BazaScreen;
import pl.rynekklikacz.gui.ZakupToast;

public final class Wystawiacz {
   private static final long WAZNOSC = 172800000L;
   private static final long TRZYMAJ = 500L;
   private static final long TRZYMAJ_AUTO = 250L;
   private static final int ZIELONY = -10755185;
   private static final int ZLOTY = -865972;
   private static long ostatniePrzeniesienie;
   private static ItemStack trzymany = ItemStack.EMPTY;
   private static int przywroc = -1;
   private static int powrotEtap;
   private static long powrotT;
   private static long powrotOkno;
   private static int powrotKliki;
   public static final int SLOT_POWROT = 53;
   private static long trzymanyOd;
   public static String status = "";

   private Wystawiacz() {
   }

   public static List<Zakupy.Zakup> czekajace() {
      long teraz = System.currentTimeMillis();
      List<Zakupy.Zakup> l = new ArrayList<>();

      for (Zakupy.Zakup z : Zakupy.wszystkie()) {
         if (!z.wystawiono && !z.sprzedano && teraz - z.czas < 604800000L) {
            l.add(z);
         }
      }

      return l;
   }

   /** true tylko dla slotu, w którym po zakupie pojawiło się coś nowego */
   private static boolean nowy(Zakupy.Zakup z, int slot, ItemStack s) {
      return z.przedtem != null && slot >= 0 && slot < z.przedtem.length && s.getCount() > z.przedtem[slot];
   }

   /** Najstarszy zakup, którego przedmiot nadal jest w ekwipunku (lista jest od najnowszych). */
   private static Zakupy.Zakup najstarszy(MinecraftClient mc, List<Zakupy.Zakup> l) {
      PlayerInventory inv = mc.player.getInventory();
      for (int i = l.size() - 1; i >= 0; i--) {
         Zakupy.Zakup z = l.get(i);
         for (int s = 0; s < 36; s++) {
            ItemStack st = inv.main.get(s);
            if (!st.isEmpty() && Skaner.grupa(st).equals(z.grupa) && nowy(z, s, st)) {
               return z;
            }
         }
      }
      return null;
   }

   public static boolean wTrakcie() {
      return powrotEtap != 0;
   }

   private static void klikPowrot(MinecraftClient mc) {
      ScreenHandler h = mc.player.currentScreenHandler;
      ClientPlayNetworkHandler net = mc.getNetworkHandler();
      if (net != null && h.syncId != 0 && 53 < h.slots.size()) {
         net.sendPacket(new ClickSlotC2SPacket(h.syncId, h.getRevision(), 53, 0, SlotActionType.PICKUP, ItemStack.EMPTY, new Int2ObjectOpenHashMap()));
         powrotKliki++;
         powrotT = System.currentTimeMillis();
         status = "Wracam na rynek · klik " + powrotKliki + "/3 w slot 53";
      }
   }

   private static void powrot(MinecraftClient mc) {
      if (powrotEtap != 0) {
         long t = System.currentTimeMillis();
         ClientPlayNetworkHandler net = mc.getNetworkHandler();
         if (net == null) {
            powrotEtap = 0;
         } else if (powrotEtap == 1) {
            if (t - powrotT < 5000L) {
               status = "Wracam na rynek za " + (5L - (t - powrotT) / 1000L) + " s";
            } else {
               net.sendChatCommand("ah");
               powrotEtap = 2;
               powrotT = t;
               powrotOkno = 0L;
               powrotKliki = 0;
               status = "Wracam na rynek: /ah";
            }
         } else if (powrotEtap != 2) {
            if (t - powrotT >= 500L) {
               if (powrotKliki < 3) {
                  klikPowrot(mc);
               } else {
                  powrotEtap = 0;
                  status = "Z powrotem na rynku · Start";
                  if (!Klikacz.dziala()) {
                     Klikacz.start();
                  }
               }
            }
         } else {
            boolean okno = mc.currentScreen instanceof HandledScreen && mc.player.currentScreenHandler.syncId != 0;
            if (okno) {
               if (powrotOkno == 0L) {
                  powrotOkno = t;
               }

               if (t - powrotOkno >= 300L) {
                  klikPowrot(mc);
                  powrotEtap = 3;
               }
            } else if (t - powrotT > 6000L) {
               status = "/ah nie otworzyło okna";
               powrotEtap = 0;
            }
         }
      }
   }

   public static void tick(MinecraftClient mc) {
      if (mc.player != null) {
         powrot(mc);
         if (Ustawienia.autoWystaw()) {
            List<Zakupy.Zakup> czekajace = czekajace();
            if (czekajace.isEmpty()) {
               trzymany = ItemStack.EMPTY;
            } else if (Limit.pelny()) {
               status = "Limit " + Limit.wystawione() + "/" + Limit.max() + " (" + Limit.nazwaRangi() + "), czekam na sprzedaż";
            } else {
               Zakupy.Zakup z = najstarszy(mc, czekajace);
               if (z != null) {
                  przenies(mc, List.of(z));
                  wystaw(mc, List.of(z));
               }
            }
         }
      }
   }

   private static void przenies(MinecraftClient mc, List<Zakupy.Zakup> czekajace) {
      PlayerInventory inv = mc.player.getInventory();
      if (mc.currentScreen == null) {
         for (Zakupy.Zakup z : czekajace) {
            for (int i = 0; i < 9; i++) {
               ItemStack s = (ItemStack)inv.main.get(i);
               if (!s.isEmpty() && Skaner.grupa(s).equals(z.grupa) && nowy(z, i, s)) {
                  if (!z.naPasku) {
                     z.naPasku = true;
                     Zakupy.zmieniono();
                     if (!z.auto) {
                        status = "Na pasku: weź do ręki, żeby wystawić";
                        mc.getToastManager()
                           .add(
                              new ZakupToast(s.copy(), "Gotowe do wystawienia", z.nazwa + " jest na pasku", "weź do ręki → /wystaw", -865972, -7629657)
                           );
                     }
                  }

                  if (z.auto && inv.selectedSlot != i) {
                     if (przywroc < 0) {
                        przywroc = inv.selectedSlot;
                     }

                     inv.setSelectedSlot(i);
                     ClientPlayNetworkHandler net = mc.getNetworkHandler();
                     if (net != null) {
                        net.sendPacket(new UpdateSelectedSlotC2SPacket(i));
                     }

                     status = "Biorę " + z.nazwa + " do ręki";
                  }
                  break;
               }
            }

            boolean naPasku = false;
            for (int i = 0; i < 9; i++) {
               ItemStack s = inv.main.get(i);
               naPasku |= !s.isEmpty() && Skaner.grupa(s).equals(z.grupa) && nowy(z, i, s);
            }
            if (!naPasku) {
               long teraz = System.currentTimeMillis();
               if (teraz - ostatniePrzeniesienie < 500L) {
                  return;
               }

               for (int ix = 9; ix < 36; ix++) {
                  ItemStack s = (ItemStack)inv.main.get(ix);
                  if (!s.isEmpty() && Skaner.grupa(s).equals(z.grupa) && nowy(z, ix, s)) {
                     int wolny = -1;

                     for (int h = 0; h < 9; h++) {
                        if (((ItemStack)inv.main.get(h)).isEmpty()) {
                           wolny = h;
                           break;
                        }
                     }

                     if (wolny < 0) {
                        status = "Brak wolnego miejsca na pasku";
                        return;
                     }

                     ScreenHandler hd = mc.player.currentScreenHandler;

                     for (Slot sl : hd.slots) {
                        if (sl.inventory == inv && sl.getIndex() == ix) {
                           ClientPlayNetworkHandler net = mc.getNetworkHandler();
                           if (net != null) {
                              net.sendPacket(
                                 new ClickSlotC2SPacket(
                                    hd.syncId,
                                    hd.getRevision(),
                                    sl.id,
                                    wolny,
                                    SlotActionType.SWAP,
                                    ItemStack.EMPTY,
                                    new Int2ObjectOpenHashMap()
                                 )
                              );
                           }

                           ostatniePrzeniesienie = teraz;
                           status = "Przenoszę " + z.nazwa + " na pasek";
                           return;
                        }
                     }

                     return;
                  }
               }
            }
         }
      }
   }

   private static void wystaw(MinecraftClient mc, List<Zakupy.Zakup> czekajace) {
      ItemStack reka = mc.player.getMainHandStack();
      if (mc.currentScreen == null && !reka.isEmpty()) {
         String grupa = Skaner.grupa(reka);
         List<Zakupy.Zakup> pasujace = new ArrayList<>();

         for (Zakupy.Zakup z : czekajace) {
            if (z.grupa.equals(grupa) && nowy(z, mc.player.getInventory().selectedSlot, reka)) {
               pasujace.add(z);
            }
         }

         if (pasujace.isEmpty()) {
            trzymany = ItemStack.EMPTY;
         } else {
            long teraz = System.currentTimeMillis();
            if (!ItemStack.areEqual(trzymany, reka)) {
               trzymany = reka.copy();
               trzymanyOd = teraz;
            } else {
               boolean auto = pasujace.stream().anyMatch(zx -> zx.auto);
               if (teraz - trzymanyOd >= (auto ? 250L : 500L)) {
                  trzymany = ItemStack.EMPTY;
                  List<Zakupy.Zakup> uzyte = new ArrayList<>();
                  int suma = 0;
                  double koszt = 0.0;

                  for (Zakupy.Zakup zx : pasujace) {
                     if (!uzyte.isEmpty() && suma + zx.ilosc > reka.getCount()) {
                        break;
                     }

                     uzyte.add(zx);
                     suma += zx.ilosc;
                     koszt += zx.cena;
                  }

                  int ilosc = Math.min(reka.getCount(), suma);
                  double kosztSzt = koszt / Math.max(1, suma);
                  double kosztCalosci = kosztSzt * ilosc;
                  long bezStraty = (long)Math.ceil(kosztCalosci * (1.0 + Ustawienia.profit() / 100.0) / 0.97);
                  Analiza an = Snajper.analizaDowolna(grupa);
                  double rynek = an != null && an.rynkowa > 0.0 ? an.rynkowa : uzyte.get(0).rynkowa;
                  long cel;
                  if (rynek <= 0.0) {
                     cel = bezStraty;
                  } else if (rynek >= 100.0) {
                     cel = (long)((Math.floor(rynek) - 1.0) * ilosc);
                  } else {
                     cel = (long)Math.floor(rynek * ilosc) - 1L;
                  }

                  // Nie wystawiaj powyżej rynku tylko po to, aby wymusić zadany zysk.
                  // Jeśli rynek nie pozwala osiągnąć ustawionego profitu, poczekaj na lepszą cenę.
                  if (rynek > 0.0 && cel < bezStraty) {
                     status = "Czekam: rynek za tani na profit " + Ustawienia.profit() + "%";
                     return;
                  }
                  boolean podniesiona = false;
                  long cena = rynek > 0.0 ? cel : bezStraty;
                  ClientPlayNetworkHandler net = mc.getNetworkHandler();
                  if (net != null) {
                     int sl = mc.player.getInventory().selectedSlot;
                     net.sendChatCommand("wystaw " + ilosc + " " + cena);
                     if (auto && przywroc >= 0 && przywroc != mc.player.getInventory().selectedSlot) {
                        mc.player.getInventory().setSelectedSlot(przywroc);
                        net.sendPacket(new UpdateSelectedSlotC2SPacket(przywroc));
                     }

                     przywroc = -1;
                     if (auto && Ustawienia.autoPowrot()) {
                        powrotEtap = 1;
                        powrotT = teraz;
                     }

                     for (Zakupy.Zakup zx : uzyte) {
                        zx.wystawiono = true;
                        zx.cenaWystawienia = cena;
                        zx.iloscWystawienia = ilosc;
                        zx.czasWystawienia = teraz;
                     }

                     // połączone stacki: reszta nadal ma być rozpoznana jako kupiona
                     for (Zakupy.Zakup inny : czekajace()) {
                        if (inny.przedtem != null && sl < inny.przedtem.length && inny.grupa.equals(grupa)) {
                           inny.przedtem[sl] = Math.max(0, inny.przedtem[sl] - ilosc);
                        }
                     }
                     Zakupy.zmieniono();
                     Limit.wystawiono(cena, uzyte);
                     double zysk = cena * 0.97 - kosztCalosci;
                     status = "Wystawiono " + uzyte.get(0).nazwa + " za " + BazaScreen.cenaD(cena);
                     mc.getToastManager()
                        .add(
                           new ZakupToast(
                              reka.copy(),
                              "Wystawiono!",
                              uzyte.get(0).nazwa + " · " + BazaScreen.cenaD(cena) + (ilosc > 1 ? " (" + ilosc + " szt.)" : ""),
                              "zysk po 3%: +" + BazaScreen.cenaD(zysk) + (podniesiona ? " · cena min. z zyskiem" : " · rynek " + BazaScreen.krotkoD(rynek)),
                              -10755185,
                              podniesiona ? -865972 : -10755185
                           )
                        );
                     mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.2F));
                  }
               }
            }
         }
      } else {
         trzymany = ItemStack.EMPTY;
      }
   }
}
