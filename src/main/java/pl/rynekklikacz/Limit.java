package pl.rynekklikacz;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;

/** Limit wystawionych przedmiotów zależny od rangi. */
public final class Limit {
   public static final String[] RANGI = {"Auto", "Gracz", "VIP", "SVIP", "GVIP"};
   private static final int[] LIMITY = {0, 3, 5, 7, 10};
   private static final Pattern RANGA = Pattern.compile("(?<![\\p{L}\\p{N}_])(GVIP|SVIP|VIP)(?![\\p{L}\\p{N}_])", Pattern.CASE_INSENSITIVE);

   private static class Oferta {
      long czas;
      long cena;
   }

   private static class Dane {
      int ranga;
      List<Oferta> oferty = new ArrayList<>();
   }

   private static Dane dane;
   private static long blokada;           // serwer odmówił: czekamy do tego czasu
   private static long ostatnieCzas;
   private static List<Zakupy.Zakup> ostatnie;

   private static Path plik() {
      return FabricLoader.getInstance().getGameDir().resolve("rynekklikacz").resolve("limit.json");
   }

   private static Dane dane() {
      if (dane == null) {
         try {
            dane = new Gson().fromJson(Files.readString(plik()), new TypeToken<Dane>() {}.getType());
         } catch (Exception e) {
         }
         if (dane == null) dane = new Dane();
      }
      return dane;
   }

   private static void zapisz() {
      try {
         Files.createDirectories(plik().getParent());
         Files.writeString(plik(), new Gson().toJson(dane()));
      } catch (Exception e) {
      }
   }

   public static int wybrana() {
      return Math.floorMod(dane().ranga, RANGI.length);
   }

   public static void nastepnaRanga() {
      dane().ranga = (wybrana() + 1) % RANGI.length;
      blokada = 0;
      zapisz();
   }

   private static int wykryta() {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.player == null || mc.getNetworkHandler() == null) return 1;
      String nick = mc.player.getName().getString();
      String tekst = mc.player.getDisplayName().getString();
      PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
      if (e != null) {
         if (e.getDisplayName() != null) tekst += " " + e.getDisplayName().getString();
         if (e.getScoreboardTeam() != null) {
            tekst += " " + Team.decorateName(e.getScoreboardTeam(), Text.literal(nick)).getString();
         }
      }
      Matcher m = RANGA.matcher(tekst.replace(nick, " "));
      if (!m.find()) return 1;
      return switch (m.group(1).toUpperCase(Locale.ROOT)) {
         case "GVIP" -> 4;
         case "SVIP" -> 3;
         default -> 2;
      };
   }

   private static int ranga() {
      return wybrana() == 0 ? wykryta() : wybrana();
   }

   public static String nazwaRangi() {
      return wybrana() == 0 ? "Auto (" + RANGI[wykryta()] + ")" : RANGI[wybrana()];
   }

   public static int max() {
      return LIMITY[ranga()];
   }

   public static int wystawione() {
      long teraz = System.currentTimeMillis();
      if (dane().oferty.removeIf(o -> teraz - o.czas > 86400000L)) zapisz();
      return dane().oferty.size();
   }

   public static boolean pelny() {
      return System.currentTimeMillis() < blokada || wystawione() >= max();
   }

   public static void wystawiono(long cena, List<Zakupy.Zakup> uzyte) {
      Oferta o = new Oferta();
      o.czas = System.currentTimeMillis();
      o.cena = cena;
      dane().oferty.add(o);
      ostatnie = new ArrayList<>(uzyte);
      ostatnieCzas = o.czas;
      zapisz();
   }

   /** Sprzedane: usuń ofertę o tej cenie, a gdy nie pasuje żadna, najstarszą. */
   public static void sprzedano(double kwota) {
      blokada = 0;
      if (dane().oferty.isEmpty()) return;
      int i = -1;
      double najlepsza = Double.MAX_VALUE;
      for (int j = 0; j < dane().oferty.size(); j++) {
         double roznica = Math.abs(dane().oferty.get(j).cena - kwota);
         if (roznica <= Math.max(2.0, Math.abs(kwota) * 0.04) && roznica < najlepsza) {
            najlepsza = roznica;
            i = j;
         }
      }
      // Jeśli title nie zawiera kwoty zgodnej z ofertą, nie zwalniaj losowego miejsca.
      if (i < 0) return;
      dane().oferty.remove(i);
      zapisz();
   }

   /** Ręczne zwolnienie miejsca z zakładki Opcje. */
   public static void zwolnij() {
      if (dane().oferty.isEmpty()) return;
      int najstarsza = 0;
      for (int i = 1; i < dane().oferty.size(); i++) {
         if (dane().oferty.get(i).czas < dane().oferty.get(najstarsza).czas) najstarsza = i;
      }
      dane().oferty.remove(najstarsza);
      blokada = 0;
      zapisz();
   }

   /** Serwer odmówił wystawienia z powodu limitu. */
   public static void czat(Text t) {
      String s = t.getString().toLowerCase(Locale.ROOT);
      if (ostatnie == null || System.currentTimeMillis() - ostatnieCzas > 4000L || s.contains(":")) return;
      boolean odmowa = s.contains("limit") || s.contains("maksymaln")
         || (s.contains("nie możesz") && s.contains("wystaw"));
      if (!odmowa) return;
      for (Zakupy.Zakup z : ostatnie) z.wystawiono = false;
      Zakupy.zmieniono();
      ostatnie = null;
      if (!dane().oferty.isEmpty()) dane().oferty.remove(dane().oferty.size() - 1);
      blokada = System.currentTimeMillis() + 600000L; // spróbuj znowu po 10 min lub po sprzedaży
      zapisz();
   }
}
