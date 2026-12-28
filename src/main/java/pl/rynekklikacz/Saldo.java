package pl.rynekklikacz;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.util.Formatting;

/** Czyta "Stan konta" z bocznej tabelki. Zwraca -1, gdy się nie da. */
public final class Saldo {
   private static final Pattern KONTO = Pattern.compile("stan konta\\D*?(\\d[\\d ,.]*)\\s*(mld|mln|tys|k|m|b)?", Pattern.CASE_INSENSITIVE);

   public static double kwota(String liczba, String sufiks) {
      String n = liczba.replace(" ", "");
      String s = sufiks == null ? "" : sufiks.toLowerCase(Locale.ROOT);
      n = s.isEmpty() ? n.replace(",", "") : n.replace(',', '.');
      double mnoznik = switch (s) {
         case "k", "tys" -> 1e3;
         case "m", "mln" -> 1e6;
         case "b", "mld" -> 1e9;
         default -> 1;
      };
      try {
         return Double.parseDouble(n) * mnoznik;
      } catch (NumberFormatException e) {
         return -1;
      }
   }

   public static double stan() {
      MinecraftClient mc = MinecraftClient.getInstance();
      if (mc.world == null) return -1;
      Scoreboard sb = mc.world.getScoreboard();
      ScoreboardObjective cel = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
      if (cel == null) return -1;
      for (ScoreboardEntry e : sb.getScoreboardEntries(cel)) {
         Team team = sb.getScoreHolderTeam(e.owner());
         String linia = Formatting.strip(Team.decorateName(team, e.name()).getString());
         Matcher m = KONTO.matcher(linia);
         if (m.find()) return kwota(m.group(1), m.group(2));
      }
      return -1;
   }
}
