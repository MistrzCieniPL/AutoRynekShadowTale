package pl.rynekklikacz.gui;

import net.minecraft.util.Formatting;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.ToastManager;
import net.minecraft.client.toast.Toast.Visibility;

public class ZakupToast implements Toast {
   private static final int SZER = 220;
   private static final int WYS = 42;
   private final ItemStack ikona;
   private final String tytul;
   private final String linia1;
   private final String linia2;
   private final int kolor;
   private final int kolor2;
   private Visibility widocznosc = Visibility.SHOW;
   private long czas;

   public ZakupToast(ItemStack ikona, String tytul, String linia1, String linia2, int kolor, int kolor2) {
      this.ikona = ikona;
      this.tytul = tytul;
      this.linia1 = linia1;
      this.linia2 = linia2;
      this.kolor = kolor;
      this.kolor2 = kolor2;
   }

   public int getWidth() {
      return 220;
   }

   public int getHeight() {
      return 42;
   }

   public Visibility getVisibility() {
      return this.widocznosc;
   }

   public void update(ToastManager manager, long time) {
      this.czas = time;
      this.widocznosc = time >= 7000.0 * manager.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
   }

   public void draw(DrawContext c, TextRenderer tr, long startTime) {
      Draw.box(c, 0, 0, 220, 42, 0xFF111522, Draw.mix(0xFF35435B, this.kolor, 0.45F));
      c.fillGradient(1, 1, 219, 21, Draw.alpha(this.kolor, 34), Draw.alpha(this.kolor, 0));
      c.fill(1, 4, 3, 38, this.kolor);
      float t = (float)(this.czas % 1600L) / 1600.0F;
      int bx = (int)(-40.0F + 300.0F * t);

      for (int i = 0; i < 40; i++) {
         int xx = bx + i;
         if (xx > 1 && xx < 219) {
            float k = 1.0F - Math.abs(i - 20) / 20.0F;
            c.fill(xx, 40, xx + 1, 41, Draw.alpha(this.kolor, (int)(192.0F * k)));
         }
      }

      Draw.box(c, 8, 9, 24, 24, 0xFF171D2B, Draw.mix(0xFF35435B, this.kolor, 0.6F));
      c.getMatrices().push();
      c.getMatrices().translate(12.0F, 13.0F, 0.0F);
      c.drawItem(this.ikona, 0, 0);
      c.drawStackOverlay(tr, this.ikona, 0, 0);
      c.getMatrices().pop();
      c.drawText(tr, Text.literal(this.tytul).formatted(Formatting.BOLD), 38, 6, this.kolor, false);
      c.drawText(tr, Draw.trim(tr, this.linia1, 176), 38, 17, 0xFFF2F5FF, false);
      c.drawText(tr, Draw.trim(tr, this.linia2, 176), 38, 28, this.kolor2, false);
   }
}
