package pl.rynekklikacz;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Sprzedaże wyłapywane z title/subtitle i czatu. */
public final class Sprzedaze {
   public static class Sprzedaz {
      public long czas;
      public String opis;
      public double kwota;
   }

   private static final Pattern KWOTA = Pattern.compile("(?:^\\s*\\+\\s*\\$?\\s*|\\$\\s*)(\\d[\\d ,.]*)\\s*(mld|mln|tys|k|m|b)?", Pattern.CASE_INSENSITIVE);
   private static List<Sprzedaz> lista;
   private static String ostatni = "";
   private static long ostatniCzas;
   private static double ostatniaKwota = Double.NaN;

   private static Path folder() {
      return FabricLoader.getInstance().getGameDir().resolve("rynekklikacz");
   }

   public static List<Sprzedaz> wszystkie() {
      if (lista == null) {
         try {
            lista = new Gson().fromJson(Files.readString(folder().resolve("sprzedaze.json")),
               new TypeToken<List<Sprzedaz>>() {}.getType());
         } catch (Exception e) {
         }
         if (lista == null) lista = new ArrayList<>();
      }
      return lista;
   }

   public static void komunikat(Text t, boolean title) {
      String s = Formatting.strip(t.getString()).trim();
      String male = s.toLowerCase(Locale.ROOT);
      if (title) log("TITLE " + s);
      else if (male.contains("$")) log("CZAT " + s);
      // czat z dwukropkiem to zwykle wiadomość gracza, więc go pomijamy
      if (!title && s.contains(":")) return;
      boolean sprzedazTekst = male.contains("sprzeda") || male.contains("kupił od ciebie");
      boolean titleKwota = title && s.matches("(?i)\\s*\\+\\s*\\$?\\s*\\d[\\d ,.]*\\s*(mld|mln|tys|k|m|b)?\\s*");
      if (!sprzedazTekst && !titleKwota) return;
      Matcher m = KWOTA.matcher(s);
      if (!m.find()) return;
      long teraz = System.currentTimeMillis();
      double kwota = Saldo.kwota(m.group(1), m.group(2));
      if (kwota <= 0) return;
      // Title i subtitle często powtarzają tę samą kwotę.
      if ((s.equals(ostatni) || Math.abs(kwota - ostatniaKwota) < 0.01)
            && teraz - ostatniCzas < 2500L) return;
      ostatni = s;
      ostatniCzas = teraz;
      ostatniaKwota = kwota;
      Sprzedaz x = new Sprzedaz();
      x.czas = teraz;
      x.opis = s;
      x.kwota = kwota;
      wszystkie().add(0, x);
      Limit.sprzedano(x.kwota);
      try {
         Files.createDirectories(folder());
         Files.writeString(folder().resolve("sprzedaze.json"), new Gson().toJson(lista));
      } catch (Exception e) {
      }
   }

   private static void log(String s) {
      try {
         Files.createDirectories(folder());
         Files.writeString(folder().resolve("komunikaty.log"), s + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      } catch (Exception e) {
      }
   }
}
