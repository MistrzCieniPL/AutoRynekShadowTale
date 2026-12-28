package pl.rynekklikacz;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.util.Formatting;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.client.MinecraftClient;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import pl.rynekklikacz.gui.BazaScreen;
import pl.rynekklikacz.gui.ZakupToast;

public final class Snajper {
   public static final int SLOT_POTWIERDZ = 11;
   private static final long PRZERWA = 55L;
   private static final long LIMIT = 6000L;
   private static final int MAX_PROB = 30;
   private static final int ZIELONY = -10755185;
   private static final int CZERWONY = -1090725;
   private static Set<String> cele;
   private static int celeWersja;
   private static final Map<String, Analiza> analizy = new HashMap<>();
   private static long analizyCzas;
   private static int analizyBaza = -1;
   private static int analizyProfit = -1;
   private static int analizyCele = -1;
   private static final Map<String, Long> pominiete = new HashMap<>();
   private static volatile Snajper.Stan stan = Snajper.Stan.NIC;
   private static int slot;
   private static ItemStack cel = ItemStack.EMPTY;
   private static Wpis wpis;
   private static Analiza celAnaliza;
   private static int syncListy;
   private static int syncPotw;
   private static boolean kliknieto;
   private static long start;
   private static long ostatniKlik;
   private static long kiedyPusto;
   private static int proby;
   private static int przed;
   private static int[] sloty;
   private static boolean czatOk;
   private static int kupione;
   public static String status = "";
   private static long przeglad;

   private Snajper() {
   }

   private static Path plik() {
      return FabricLoader.getInstance().getGameDir().resolve("rynekklikacz").resolve("cele.json");
   }

   public static Set<String> cele() {
      if (cele == null) {
         cele = new LinkedHashSet<>();

         try {
            if (Files.exists(plik())) {
               List<String> l = (List<String>)new Gson()
                  .fromJson(Files.readString(plik(), StandardCharsets.UTF_8), (new TypeToken<List<String>>() {}).getType());
               if (l != null) {
                  cele.addAll(l);
               }
            }
         } catch (Exception var1) {
         }
      }

      return cele;
   }

   public static boolean chce(String grupa) {
      return cele().contains(grupa);
   }

   public static void przelacz(String grupa) {
      if (!cele().remove(grupa)) {
         cele.add(grupa);
      }

      celeWersja++;

      try {
         Files.createDirectories(plik().getParent());
         Files.writeString(plik(), new Gson().toJson(new ArrayList<>(cele)), StandardCharsets.UTF_8);
      } catch (Exception var2) {
      }
   }

   public static int celeWersja() {
      return celeWersja;
   }

   public static boolean zajety() {
      return stan != Snajper.Stan.NIC;
   }

   public static int kupione() {
      return kupione;
   }

   public static Analiza analiza(String grupa) {
      long teraz = System.currentTimeMillis();
      int profit = Ustawienia.profit();
      boolean stare = teraz - analizyCzas > 3000L && analizyBaza != Skaner.wersja();
      if (stare || analizyProfit != profit || analizyCele != celeWersja) {
         analizy.clear();
         Map<String, List<Wpis>> grupy = new HashMap<>();

         for (Wpis w : Skaner.wszystkie()) {
            String g = w.grupa();
            if (cele().contains(g)) {
               grupy.computeIfAbsent(g, k -> new ArrayList<>()).add(w);
            }
         }

         for (Entry<String, List<Wpis>> e : grupy.entrySet()) {
            analizy.put(e.getKey(), new Analiza(e.getValue(), profit));
         }

         analizyCzas = teraz;
         analizyBaza = Skaner.wersja();
         analizyProfit = profit;
         analizyCele = celeWersja;
      }

      return analizy.get(grupa);
   }

   public static Analiza analizaDowolna(String grupa) {
      List<Wpis> l = new ArrayList<>();

      for (Wpis w : Skaner.wszystkie()) {
         if (w.grupa().equals(grupa)) {
            l.add(w);
         }
      }

      return l.isEmpty() ? null : new Analiza(l, Ustawienia.profit());
   }

   public static void widzi(MinecraftClient mc, int s, ItemStack stack, Wpis w) {
      if (w != null && stan == Snajper.Stan.NIC && Klikacz.dziala() && !cele().isEmpty()) {
         if (cele().contains(w.grupa())) {
            long teraz = System.currentTimeMillis();
            Long pom = pominiete.get(w.klucz);
            if (pom == null || teraz >= pom) {
               Analiza an = analiza(w.grupa());
               double c = w.zaSztukeD();
               Reguly.Regula reg = Reguly.get(w.grupa());
               if (!Reguly.pasujeIlosc(w.grupa(), w.ilosc)) {
                  return;
               }
               double saldo = Saldo.stan();
               if (saldo >= 0 && w.cena > saldo) {
                  status = "Za mało kasy na " + w.nazwa;
                  return;
               }
               double limit = reg.cena > 0 ? reg.cena : (an != null && an.jestLow() ? an.progLow : -1);
               if (limit < 0) {
                  status = "Widzę " + w.nazwa + " za " + BazaScreen.cenaD(w.cena) + " · za mało danych o cenie";
               } else if (c > 0.0 && c <= limit) {
                  ScreenHandler h = mc.player.currentScreenHandler;
                  slot = s;
                  cel = stack.copy();
                  wpis = w;
                  celAnaliza = an;
                  syncListy = h.syncId;
                  syncPotw = -1;
                  kliknieto = false;
                  start = teraz;
                  ostatniKlik = 0L;
                  kiedyPusto = 0L;
                  proby = 0;
                  czatOk = false;
                  przed = ile(mc, cel);
                  sloty = new int[36];
                  for (int i = 0; i < 36; i++) {
                     ItemStack o = mc.player.getInventory().main.get(i);
                     sloty[i] = !o.isEmpty() && Skaner.grupa(o).equals(w.grupa()) ? o.getCount() : 0;
                  }
                  status = "Kupuję " + w.nazwa + " za " + BazaScreen.cenaD(w.cena);
                  stan = Snajper.Stan.OFERTA;
                  tick(mc);
               } else {
                  status = "Widzę " + w.nazwa + " za " + BazaScreen.cenaD(c) + (w.ilosc > 1 ? "/szt." : "") + " · limit " + BazaScreen.cenaD(limit);
               }
            }
         }
      }
   }

   public static void czat(Text t) {
      if (stan != Snajper.Stan.NIC) {
         String m = Formatting.strip(t.getString()).toLowerCase(Locale.ROOT);
         if (!m.contains(":") && (m.contains("nie stać") || m.contains("nie masz wystarczaj"))) {
            porazka(MinecraftClient.getInstance(), "Nie stać Cię");
            return;
         }
         String s = Formatting.strip(t.getString()).toLowerCase(Locale.ROOT);
         if (!s.contains("nie ") && !s.contains("brak")) {
            if (s.contains("zakupi") || s.contains("kupił") || s.contains("kupiono") || s.contains("kupiles")) {
               czatOk = true;
            }
         }
      }
   }

   private static int ile(MinecraftClient mc, ItemStack wzor) {
      if (mc.player == null) {
         return 0;
      } else {
         String nazwa = wzor.getName().getString();
         int n = 0;

         for (ItemStack s : mc.player.getInventory().main) {
            if (!s.isEmpty() && s.getItem() == wzor.getItem() && s.getName().getString().equals(nazwa)) {
               n += s.getCount();
            }
         }

         return n;
      }
   }

   private static void klik(MinecraftClient mc, int s) {
      ClientPlayNetworkHandler net = mc.getNetworkHandler();
      ScreenHandler h = mc.player.currentScreenHandler;
      if (net != null && h.syncId != 0) {
         net.sendPacket(new ClickSlotC2SPacket(h.syncId, h.getRevision(), s, 0, SlotActionType.PICKUP, ItemStack.EMPTY, new Int2ObjectOpenHashMap()));
         ostatniKlik = System.currentTimeMillis();
      }
   }

   public static void przeglad(MinecraftClient mc) {
      przeglad = System.currentTimeMillis();
      if (stan == Snajper.Stan.NIC && mc.player != null && Klikacz.dziala() && !cele().isEmpty() && Klikacz.rynek(mc.currentScreen)) {
         ScreenHandler h = mc.player.currentScreenHandler;

         for (int i = 0; i < Skaner.SLOTY.length && stan == Snajper.Stan.NIC; i++) {
            Wpis w = Skaner.wpis(i);
            ItemStack s = Skaner.widziany(i);
            int sl = Skaner.SLOTY[i];
            if (w != null && s != null && sl < h.slots.size() && ItemStack.areEqual(h.getSlot(sl).getStack(), s)) {
               widzi(mc, sl, s, w);
            }
         }
      }
   }

   public static void tick(MinecraftClient mc) {
      if (mc.player != null) {
         if (stan != Snajper.Stan.NIC) {
            long teraz = System.currentTimeMillis();
            if (czatOk || ile(mc, cel) > przed) {
               sukces(mc);
            } else if (teraz - start > 6000L || proby > 30) {
               porazka(mc, proby > 0 ? "Nie weszło po " + proby + " próbach" : "Oferta zniknęła");
            } else if (teraz - ostatniKlik >= 55L) {
               ScreenHandler h = mc.player.currentScreenHandler;
               if (h.syncId == 0) {
                  if (kiedyPusto == 0L) {
                     kiedyPusto = teraz;
                  }

                  if (teraz - kiedyPusto > 1500L) {
                     porazka(mc, "Okno się zamknęło");
                  }
               } else {
                  kiedyPusto = 0L;
                  if (stan == Snajper.Stan.OFERTA) {
                     ItemStack s = slot < h.slots.size() ? h.getSlot(slot).getStack() : ItemStack.EMPTY;
                     boolean jest = ItemStack.areItemsAndComponentsEqual(s, cel);
                     if (h.syncId != syncListy) {
                        if (!kliknieto && (jest || Klikacz.rynek(mc.currentScreen))) {
                           syncListy = h.syncId;
                        } else {
                           stan = Snajper.Stan.POTWIERDZ;
                           syncPotw = h.syncId;
                        }
                     }

                     if (stan == Snajper.Stan.OFERTA) {
                        if (jest) {
                           klik(mc, slot);
                           kliknieto = true;
                        } else if (!kliknieto && teraz - start > 1200L) {
                           porazka(mc, "Ktoś był szybszy");
                        }

                        return;
                     }
                  }

                  if (stan == Snajper.Stan.POTWIERDZ) {
                     if (h.syncId == syncPotw) {
                        boolean toTo = false;
                        for (int i = 0; i < Math.min(27, h.slots.size()); i++) {
                           ItemStack o = h.getSlot(i).getStack();
                           toTo |= o.getItem() == cel.getItem() && o.getCount() == cel.getCount();
                        }
                        if (!toTo) {
                           if (teraz - start > 1500L) {
                              porazka(mc, "Otworzył się inny przedmiot");
                           }
                        } else if (11 < h.slots.size()) {
                           klik(mc, 11);
                           proby++;
                           status = "Potwierdzam zakup · próba " + proby;
                        }
                     } else {
                        stan = Snajper.Stan.OFERTA;
                        syncListy = h.syncId;
                        kliknieto = false;
                     }
                  }
               }
            }
         }
      }
   }

   private static void sukces(MinecraftClient mc) {
      Wpis w = wpis;
      Analiza an = celAnaliza;
      stan = Snajper.Stan.NIC;
      kupione++;
      pominiete.put(w.klucz, System.currentTimeMillis() + 120000L);
      Skaner.wygas(w.klucz);
      Zakupy.Zakup z = new Zakupy.Zakup();
      z.czas = System.currentTimeMillis();
      z.nazwa = w.nazwa;
      z.id = w.id;
      z.grupa = w.grupa();
      z.ilosc = w.ilosc;
      z.cena = w.cena;
      z.rynkowa = an == null ? 0 : an.rynkowa;
      z.zysk = an == null ? 0 : an.zysk(w.zaSztukeD()) * w.ilosc;
      z.proby = Math.max(1, proby);
      z.item = w.item;
      z.przedtem = sloty;
      z.auto = Ustawienia.autoWystaw();
      Zakupy.dodaj(z);
      if (z.auto && mc.currentScreen != null) {
         mc.player.closeHandledScreen();
      }

      status = "Kupiono " + w.nazwa + " za " + BazaScreen.cenaD(w.cena);
      mc.getToastManager()
         .add(
            new ZakupToast(
               cel,
               "Kupiono!",
               w.nazwa + " · " + BazaScreen.cenaD(w.cena) + (w.ilosc > 1 ? " (" + w.ilosc + " szt.)" : ""),
               "zysk po 3%: +" + BazaScreen.cenaD(z.zysk) + " · rynek " + BazaScreen.krotkoD(z.rynkowa),
               -10755185,
               -10755185
            )
         );
      mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.6F));
      mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.8F));
   }

   private static void porazka(MinecraftClient mc, String powod) {
      Wpis w = wpis;
      stan = Snajper.Stan.NIC;
      double saldo = Saldo.stan();
      if (saldo >= 0 && w.cena > saldo) {
         powod = "Nie stać Cię";
      }
      if (!Klikacz.rynek(mc.currentScreen)) {
         Pilnuj.wyjdz(mc);
      }
      pominiete.put(w.klucz, System.currentTimeMillis() + (proby > 0 ? '\uea60' : 5000));
      status = "Nie kupiono: " + powod;
      mc.getToastManager().add(new ZakupToast(cel, "Nie udało się", w.nazwa + " · " + BazaScreen.cenaD(w.cena), powod, -1090725, -7629657));
      mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8F));
   }

   public static void stop() {
      stan = Snajper.Stan.NIC;
   }

   private static enum Stan {
      NIC,
      OFERTA,
      POTWIERDZ;
   }
}
