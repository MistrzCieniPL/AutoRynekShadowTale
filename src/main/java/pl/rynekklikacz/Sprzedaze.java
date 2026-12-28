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
      public double cenaZakupu;
      public double zysk;
      public String przedmiot = "";
   }

   private static final Pattern TITLE_PLUS = Pattern.compile("^\\s*\\+\\s*\\$?\\s*([0-9][0-9\\s,._]*)\\s*(mld|mln|tys|k|m|b)?\\s*$", Pattern.CASE_INSENSITIVE);
   private static final Pattern MONEY = Pattern.compile("(?:\\$\\s*([0-9][0-9\\s,._]*)\\s*(mld|mln|tys|k|m|b)?|([0-9][0-9\\s,._]*)\\s*\\$)", Pattern.CASE_INSENSITIVE);
   private static final Pattern AFTER_FOR = Pattern.compile("(?:za|for)\\s*\\$?\\s*([0-9][0-9\\s,._]*)\\s*(mld|mln|tys|k|m|b)?", Pattern.CASE_INSENSITIVE);
   private static List<Sprzedaz> lista;
   private static String ostatni = "";
   private static long ostatniCzas;
   private static long ostatniaKwota = Long.MIN_VALUE;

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
      String s = Formatting.strip(t.getString()).replace('\u00a0', ' ').trim();
      if (s.isEmpty()) return;
      String lower = s.toLowerCase(Locale.ROOT);
      log((title ? "TITLE " : "MSG ") + s);
      boolean tekstSprzedazy = lower.contains("sprzeda") || lower.contains("sprzedano") || lower.contains("kupił od ciebie")
         || lower.contains("bought your") || lower.contains("sold your") || lower.contains("został kupiony");
      if (!title && s.contains(":") && !tekstSprzedazy) return; // pomiń zwykły czat graczy, ale nie komunikaty rynku

      double kwota = -1;
      Matcher m = TITLE_PLUS.matcher(s);
      if (title && m.find()) {
         kwota = Saldo.kwota(m.group(1).replace("_", ""), m.group(2));
      } else if (tekstSprzedazy) {
         Matcher after = AFTER_FOR.matcher(s);
         if (after.find()) {
            kwota = Saldo.kwota(after.group(1).replace("_", ""), after.group(2));
         } else {
            Matcher money = MONEY.matcher(s);
            if (money.find()) {
               String number = money.group(1) != null ? money.group(1) : money.group(3);
               String suffix = money.group(1) != null ? money.group(2) : null;
               kwota = Saldo.kwota(number.replace("_", ""), suffix);
            }
         }
      }
      if (!(kwota >= 0)) return;

      long teraz = System.currentTimeMillis();
      String klucz = lower.replaceAll("\\s+", " ") + "|" + Math.round(kwota);
      long kwotaArr = Math.round(kwota);
      if ((klucz.equals(ostatni) || kwotaArr == ostatniaKwota) && teraz - ostatniCzas < 2000L) return;
      ostatni = klucz;
      ostatniaKwota = kwotaArr;
      ostatniCzas = teraz;

      Sprzedaz x = new Sprzedaz();
      x.czas = teraz;
      x.opis = s;
      x.kwota = kwota;
      polaczZZakupem(x);
      wszystkie().add(0, x);
      Limit.sprzedano(kwota);
      try {
         Files.createDirectories(folder());
         Files.writeString(folder().resolve("sprzedaze.json"), new Gson().toJson(lista));
      } catch (Exception e) {
      }
   }

   private static void polaczZZakupem(Sprzedaz s) {
      Zakupy.Zakup kandydat = null;
      for (Zakupy.Zakup z : Zakupy.wszystkie()) {
         if (z.wystawiono && !z.sprzedano && z.czasWystawienia <= s.czas
               && (kandydat == null || z.czasWystawienia < kandydat.czasWystawienia)) {
            kandydat = z;
         }
      }
      if (kandydat == null) return;

      // Jedno /wystaw może łączyć kilka kupionych stacków. Rozliczamy całą grupę.
      long czasWystawienia = kandydat.czasWystawienia;
      List<Zakupy.Zakup> grupa = new ArrayList<>();
      double koszt = 0;
      StringBuilder nazwy = new StringBuilder();
      for (Zakupy.Zakup z : Zakupy.wszystkie()) {
         if (z.wystawiono && !z.sprzedano && z.czasWystawienia == czasWystawienia) {
            grupa.add(z);
            koszt += z.cena;
            if (nazwy.length() > 0) nazwy.append(", ");
            nazwy.append(z.nazwa);
         }
      }
      if (grupa.isEmpty()) return;
      s.cenaZakupu = koszt;
      s.przedmiot = nazwy.toString();
      s.zysk = s.kwota - koszt;
      for (Zakupy.Zakup z : grupa) {
         // Przy połączonych zakupach dzielimy cenę sprzedaży proporcjonalnie do kosztu.
         double udzial = koszt > 0 ? z.cena / koszt : 1.0 / grupa.size();
         z.sprzedano = true;
         z.cenaSprzedazy = s.kwota * udzial;
         z.czasSprzedazy = s.czas;
         z.zyskRzeczywisty = z.cenaSprzedazy - z.cena;
         z.wystawiono = false;
      }
      Zakupy.zmieniono();
   }

   private static void log(String s) {
      try {
         Files.createDirectories(folder());
         Files.writeString(folder().resolve("komunikaty.log"), s + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      } catch (Exception e) {
      }
   }
}
