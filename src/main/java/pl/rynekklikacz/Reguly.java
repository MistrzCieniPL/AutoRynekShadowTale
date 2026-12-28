package pl.rynekklikacz;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** Własna cena i ilość dla celów snajpera + przełącznik anty-AFK. */
public final class Reguly {
   public static class Regula {
      public long cena;        // maks. cena za sztukę, 0 = tryb procentowy
      public int ilosc;        // 0 = dowolna
      public boolean iWiecej = true;
   }

   private static class Dane {
      Map<String, Regula> reguly = new HashMap<>();
      boolean antyAfk = true;
   }

   private static Dane dane;

   private static Path plik() {
      return FabricLoader.getInstance().getGameDir().resolve("rynekklikacz").resolve("reguly.json");
   }

   private static Dane dane() {
      if (dane == null) {
         try {
            if (Files.exists(plik())) {
               dane = new Gson().fromJson(Files.readString(plik()), new TypeToken<Dane>() {}.getType());
            }
         } catch (Exception e) {
         }
         if (dane == null) dane = new Dane();
      }
      return dane;
   }

   public static void zapisz() {
      try {
         Files.createDirectories(plik().getParent());
         Files.writeString(plik(), new Gson().toJson(dane()));
      } catch (Exception e) {
      }
   }

   public static Regula get(String grupa) {
      return dane().reguly.computeIfAbsent(grupa, k -> new Regula());
   }

   public static int maxStack(String grupa) {
      try {
         return Registries.ITEM.get(Identifier.of(grupa.split("#")[0])).getMaxCount();
      } catch (Exception e) {
         return 64;
      }
   }

   public static boolean pasujeIlosc(String grupa, int ilosc) {
      Regula r = get(grupa);
      if (r.ilosc <= 0 || maxStack(grupa) <= 1) return true;
      int chce = Math.min(r.ilosc, maxStack(grupa));
      return r.iWiecej ? ilosc >= chce : ilosc == chce;
   }

   public static boolean antyAfk() {
      return dane().antyAfk;
   }

   public static void antyAfk(boolean v) {
      dane().antyAfk = v;
      zapisz();
   }
}
