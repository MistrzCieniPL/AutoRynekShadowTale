package pl.rynekklikacz.gui;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import pl.rynekklikacz.*;

public class PanelScreen extends Screen {
   private static final int NA_STRONIE = 6;
   private boolean statystyki;
   private int strona;

   public PanelScreen() {
      super(Text.literal("EasyRynek"));
   }

   private void przycisk(String napis, int x, int y, int w, Runnable akcja) {
      this.addDrawableChild(ButtonWidget.builder(Text.literal(napis), b -> akcja.run()).dimensions(x, y, w, 20).build());
   }

   private TextFieldWidget pole(int x, int y, int w, long wartosc) {
      TextFieldWidget p = new TextFieldWidget(this.textRenderer, x, y, w, 20, Text.literal(""));
      p.setMaxLength(12);
      p.setTextPredicate(s -> s.matches("\\d*"));
      p.setText(wartosc > 0 ? Long.toString(wartosc) : "");
      return this.addDrawableChild(p);
   }

   private List<String> widoczne() {
      List<String> l = new ArrayList<>(Snajper.cele());
      strona = Math.max(0, Math.min(strona, (l.size() - 1) / NA_STRONIE));
      return l.subList(strona * NA_STRONIE, Math.min(l.size(), (strona + 1) * NA_STRONIE));
   }

   @Override
   protected void init() {
      int x = this.width / 2 - 160;
      przycisk(statystyki ? "Ceny" : "Statystyki", x, 8, 80, () -> { statystyki = !statystyki; clearAndInit(); });
      przycisk("Anty-AFK: " + (Reguly.antyAfk() ? "TAK" : "NIE"), x + 84, 8, 100, () -> { Reguly.antyAfk(!Reguly.antyAfk()); clearAndInit(); });
      przycisk("‹", x + 260, 8, 28, () -> { strona--; clearAndInit(); });
      przycisk("›", x + 292, 8, 28, () -> { strona++; clearAndInit(); });
      if (statystyki) return;
      int y = 50;
      for (String g : widoczne()) {
         Reguly.Regula r = Reguly.get(g);
         TextFieldWidget cena = pole(x + 140, y, 70, r.cena);
         cena.setChangedListener(s -> { r.cena = s.isEmpty() ? 0 : Long.parseLong(s); Reguly.zapisz(); });
         int max = Reguly.maxStack(g);
         if (max > 1) {
            TextFieldWidget ile = pole(x + 214, y, 30, r.ilosc);
            ile.setChangedListener(s -> {
               r.ilosc = s.isEmpty() ? 0 : (int) Math.min(max, Long.parseLong(s));
               Reguly.zapisz();
            });
            przycisk(r.iWiecej ? "i więcej" : "tylko", x + 248, y, 72, () -> { r.iWiecej = !r.iWiecej; Reguly.zapisz(); clearAndInit(); });
         }
         y += 24;
      }
   }

   private void napis(DrawContext c, String s, int x, int y) {
      c.drawTextWithShadow(this.textRenderer, s, x, y, -1);
   }

   @Override
   public void render(DrawContext c, int mx, int my, float delta) {
      super.render(c, mx, my, delta);
      int x = this.width / 2 - 160;
      if (!statystyki) {
         napis(c, "Przedmiot (cel snajpera)", x, 38);
         napis(c, "Cena/szt.", x + 140, 38);
         napis(c, "Ilość", x + 214, 38);
         int y = 56;
         for (String g : widoczne()) {
            String[] cz = g.split("#");
            String nazwa = cz.length > 1 ? cz[1] + (cz.length > 2 ? " " + cz[2] : "") : g;
            napis(c, this.textRenderer.trimToWidth(nazwa, 134), x, y);
            y += 24;
         }
         napis(c, "Puste pole ceny = zysk procentowy, jak dotąd.", x, 200);
         return;
      }
      double saldo = Saldo.stan();
      napis(c, "Stan konta: " + (saldo < 0 ? "nie odczytano" : "$" + Math.round(saldo)), x, 36);
      long wydane = Zakupy.wszystkie().stream().mapToLong(z -> z.cena).sum();
      double zarobione = Sprzedaze.wszystkie().stream().mapToDouble(s -> s.kwota).sum();
      napis(c, "§cKupiono: " + Zakupy.wszystkie().size() + " za $" + wydane, x, 50);
      int y = 62;
      for (Zakupy.Zakup z : Zakupy.wszystkie().stream().limit(6).toList()) {
         napis(c, z.nazwa + " x" + z.ilosc + " za $" + z.cena, x + 8, y);
         y += 11;
      }
      napis(c, "§aSprzedano: " + Sprzedaze.wszystkie().size() + " za $" + Math.round(zarobione), x, 134);
      y = 146;
      for (Sprzedaze.Sprzedaz s : Sprzedaze.wszystkie().stream().limit(6).toList()) {
         napis(c, this.textRenderer.trimToWidth(s.opis, 310), x + 8, y);
         y += 11;
      }
   }
}
