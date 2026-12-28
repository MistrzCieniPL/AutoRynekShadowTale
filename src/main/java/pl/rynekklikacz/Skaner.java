package pl.rynekklikacz;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Formatting;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.item.ItemStack;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.text.Text;
import net.minecraft.text.Style;
import net.minecraft.client.MinecraftClient;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.Registries;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.registry.RegistryWrapper.WrapperLookup;

public final class Skaner {
   public static final int[] SLOTY = new int[]{2, 3, 4, 5, 6, 7, 8, 11, 12, 13, 14, 15, 16, 17, 20, 21, 22, 23, 24, 25, 26, 29, 30, 31, 32, 33, 34, 35};
   private static final Gson GSON = new Gson();
   private static final Pattern CZAS = Pattern.compile("\\d+\\s*(d|h|m|s|dni|godz|min|sek)\\b", 2);
   private static final Pattern SLOWO = Pattern.compile("(?<!\\p{L})(koszt|cena|ceny|price)(?!\\p{L})", 66);
   private static final Pattern JEDNOSTKA = Pattern.compile("(\\d+)\\s*([dhms])\\b", 2);
   private static final Pattern NAWIAS = Pattern.compile("\\(\\s*\\$?\\s*(\\d[\\d,. ]*?)\\s*\\$?\\s*\\)");
   private static final Pattern LICZBA = Pattern.compile("(\\d[\\d .,]*)\\s*(?:(mld|mln|tys|k|m|b)\\b)?", 2);
   private static final ExecutorService ZAPIS = Executors.newSingleThreadExecutor(r -> {
      Thread t = new Thread(r, "RynekKlikacz-zapis");
      t.setDaemon(true);
      return t;
   });
   private static final ItemStack[] ostatnie = new ItemStack[SLOTY.length];
   private static final String[] klucze = new String[SLOTY.length];
   private static final Wpis[] wpisy = new Wpis[SLOTY.length];
   private static ScreenHandler handler;
   private static Map<String, Wpis> baza;
   private static boolean brudna;
   private static long zapisano;
   private static int wersja;
   private static int nowe;

   private Skaner() {
   }

   private static Path plik() {
      return FabricLoader.getInstance().getGameDir().resolve("rynekklikacz").resolve("baza.json");
   }

   private static Map<String, Wpis> baza() {
      if (baza == null) {
         baza = new LinkedHashMap<>();

         try {
            if (Files.exists(plik())) {
               List<Wpis> lista = (List<Wpis>)GSON.fromJson(Files.readString(plik(), StandardCharsets.UTF_8), (new TypeToken<List<Wpis>>() {}).getType());
               if (lista != null) {
                  for (Wpis w : lista) {
                     w.klucz = klucz(w);
                     w.cena = cena(w.lore);
                     w.wygasa = wygasa(w.lore, w.ostatni);
                     Wpis jest = baza.get(w.klucz);
                     if (jest != null) {
                        Wpis nowszy = w.ostatni >= jest.ostatni ? w : jest;
                        nowszy.pierwszy = Math.min(w.pierwszy, jest.pierwszy);
                        nowszy.razy = w.razy + jest.razy;
                        w = nowszy;
                        brudna = true;
                     }

                     baza.put(w.klucz, w);
                  }
               }
            }
         } catch (Exception var5) {
         }
      }

      return baza;
   }

   public static List<Wpis> wszystkie() {
      return new ArrayList<>(baza().values());
   }

   public static int ile() {
      return baza().size();
   }

   public static int wersja() {
      return wersja;
   }

   public static int nowe() {
      return nowe;
   }

   public static void wyczysc() {
      baza().clear();
      Arrays.fill(ostatnie, null);
      Arrays.fill(klucze, null);
      nowe = 0;
      wersja++;
      brudna = true;
      zapisz();
   }

   public static void skanuj(MinecraftClient mc) {
      skanuj(mc, false);
   }

   public static void skanuj(MinecraftClient mc, boolean wymus) {
      if (!Klikacz.dziala() || wymus) {
         if (mc.player != null && mc.world != null && Klikacz.rynek(mc.currentScreen)) {
            ScreenHandler h = mc.player.currentScreenHandler;
            if (h != handler) {
               handler = h;
               Arrays.fill(ostatnie, null);
               Arrays.fill(klucze, null);
               Arrays.fill(wpisy, null);
            }

            WrapperLookup reg = mc.world.getRegistryManager();

            for (int i = 0; i < SLOTY.length; i++) {
               if (SLOTY[i] < h.slots.size()) {
                  ItemStack s = h.getSlot(SLOTY[i]).getStack();
                  if (ostatnie[i] == null || !ItemStack.areEqual(ostatnie[i], s)) {
                     ostatnie[i] = s.copy();
                     if (s.isEmpty()) {
                        klucze[i] = null;
                        wpisy[i] = null;
                     } else {
                        try {
                           wpisy[i] = dodaj(i, ostatnie[i], reg);
                        } catch (Exception var7) {
                        }
                     }
                  }
               }
            }
         } else {
            handler = null;
         }
      }
   }

   public static String grupa(ItemStack s) {
      Wpis w = new Wpis();
      w.id = Registries.ITEM.getId(s.getItem()).toString();
      w.nazwa = Formatting.strip(s.getName().getString());
      w.kolorowa = kolorowa(s);

      for (Entry<RegistryEntry<Enchantment>> e : EnchantmentHelper.getEnchantments(s).getEnchantmentEntries()) {
         w.enchanty.add(Formatting.strip(Enchantment.getName((RegistryEntry)e.getKey(), e.getIntValue()).getString()));
      }

      return w.grupa();
   }

   static void wygas(String klucz) {
      Wpis w = baza().get(klucz);
      if (w != null) {
         w.wygasa = System.currentTimeMillis() - 1L;
         wersja++;
         brudna = true;
      }
   }

   static Wpis wpis(int i) {
      return wpisy[i];
   }

   static ItemStack widziany(int i) {
      return ostatnie[i];
   }

   static boolean kolorowa(ItemStack s) {
      Text n = (Text)s.get(DataComponentTypes.CUSTOM_NAME);
      if (n == null) {
         n = (Text)s.get(DataComponentTypes.ITEM_NAME);
      }

      if (n == null) {
         return false;
      } else if (n.getString().contains("§")) {
         return true;
      } else {
         boolean[] kolor = new boolean[]{false};
         n.visit((styl, tekst) -> {
            if (styl.getColor() != null && !tekst.isBlank()) {
               kolor[0] = true;
            }

            return Optional.empty();
         }, Style.EMPTY);
         return kolor[0];
      }
   }

   private static String klucz(Wpis w) {
      return w.id + "#" + w.ilosc + "#" + w.nazwa + "#" + String.join("|", w.enchanty) + "#" + normalizuj(w.lore);
   }

   private static Wpis dodaj(int i, ItemStack s, WrapperLookup reg) {
      Wpis w = new Wpis();
      w.id = Registries.ITEM.getId(s.getItem()).toString();
      w.nazwa = Formatting.strip(s.getName().getString());
      w.ilosc = s.getCount();
      w.kolorowa = kolorowa(s);

      for (Entry<RegistryEntry<Enchantment>> e : EnchantmentHelper.getEnchantments(s).getEnchantmentEntries()) {
         w.enchanty.add(Formatting.strip(Enchantment.getName((RegistryEntry)e.getKey(), e.getIntValue()).getString()));
      }

      LoreComponent lore = (LoreComponent)s.get(DataComponentTypes.LORE);
      if (lore != null) {
         for (Text t : lore.lines()) {
            w.lore.add(Formatting.strip(t.getString()));
         }
      }

      String k = klucz(w);
      w.klucz = k;
      w.cena = cena(w.lore);
      if (k.equals(klucze[i])) {
         return w;
      } else {
         klucze[i] = k;
         long teraz = System.currentTimeMillis();
         Wpis stary = baza().remove(k);
         if (stary != null) {
            w.pierwszy = stary.pierwszy;
            w.razy = stary.razy + 1;
         } else {
            w.pierwszy = teraz;
            w.razy = 1;
            nowe++;
         }

         w.ostatni = teraz;
         w.cena = cena(w.lore);
         w.wygasa = wygasa(w.lore, teraz);
         w.klucz = k;
         w.ustaw(s, s.toNbt(reg).toString());
         baza.put(k, w);
         Historia.dodaj(w, teraz);
         wersja++;
         brudna = true;
         return w;
      }
   }

   private static String normalizuj(List<String> lore) {
      StringBuilder sb = new StringBuilder();

      for (String l : lore) {
         boolean cenowa = l.contains("$") || SLOWO.matcher(l).find();
         if (cenowa || !CZAS.matcher(l).find()) {
            sb.append(l.trim()).append('|');
         }
      }

      return sb.toString();
   }

   private static Long dokladna(String s) {
      s = s.replace(" ", "");
      if (s.isEmpty()) {
         return null;
      } else {
         boolean przecinek = s.contains(",");
         boolean kropka = s.contains(".");
         if (przecinek && kropka) {
            if (s.lastIndexOf(44) > s.lastIndexOf(46)) {
               s = s.replace(".", "").replace(',', '.');
            } else {
               s = s.replace(",", "");
            }
         } else if (przecinek) {
            s = s.matches("\\d{1,3}(,\\d{3})+") ? s.replace(",", "") : s.replace(',', '.');
         } else if (kropka) {
            s = s.matches("\\d{1,3}(\\.\\d{3})+") ? s.replace(".", "") : s;
         }

         try {
            return Math.round(Double.parseDouble(s));
         } catch (NumberFormatException var4) {
            return null;
         }
      }
   }

   private static final Pattern KOSZT = Pattern.compile(
      "^[^\\p{L}\\p{N}]*(?:koszt|cena)\\s*:?\\s*\\$\\s*(\\d[\\d,.]*)\\s*(mld|mln|tys|k|m|b)?(?:\\s*\\(\\s*\\$\\s*(\\d[\\d,. ]*)\\))?",
      Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

   static long cena(List<String> lore) {
      for (String l : lore) {
         Matcher m = KOSZT.matcher(l);
         if (m.find()) {
            if (m.group(3) != null) {
               Long v = dokladna(m.group(3));
               if (v != null) return v;
            }
            double v = Saldo.kwota(m.group(1), m.group(2));
            return v < 0 ? -1L : Math.round(v);
         }
      }

      return -1L;
   }

   static long wygasa(List<String> lore, long widziano) {
      for (String l : lore) {
         String low = l.toLowerCase(Locale.ROOT);
         if (low.contains("wyga") || low.contains("expire")) {
            Matcher m = JEDNOSTKA.matcher(l);
            long ms = 0L;

            boolean jest;
            for (jest = false; m.find(); jest = true) {
               long v = Long.parseLong(m.group(1));
               String var12 = m.group(2).toLowerCase(Locale.ROOT);

               ms += v * switch (var12) {
                  case "d" -> 86400000L;
                  case "h" -> 3600000L;
                  case "m" -> 60000L;
                  default -> 1000L;
               };
            }

            if (jest) {
               return widziano + ms;
            }
         }
      }

      return 0L;
   }

   public static void tick() {
      Historia.tick();
      if (brudna && System.currentTimeMillis() - zapisano > 3000L) {
         zapisz();
      }
   }

   public static void zapisz() {
      Runnable r = zrzut();
      if (r != null) {
         ZAPIS.execute(r);
      }
   }

   public static void zapiszTeraz() {
      Runnable r = zrzut();
      if (r != null) {
         r.run();
      }
   }

   private static Runnable zrzut() {
      if (brudna && baza != null) {
         brudna = false;
         zapisano = System.currentTimeMillis();
         List<Wpis> kopia = new ArrayList<>(baza.size());

         for (Wpis w : baza.values()) {
            kopia.add(w.kopia());
         }

         return () -> {
            synchronized (ZAPIS) {
               try {
                  Path p = plik();
                  Files.createDirectories(p.getParent());
                  Path tmp = p.resolveSibling("baza.json.tmp");
                  Files.writeString(tmp, GSON.toJson(kopia), StandardCharsets.UTF_8);
                  Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
               } catch (Exception var5) {
               }
            }
         };
      } else {
         return null;
      }
   }
}
