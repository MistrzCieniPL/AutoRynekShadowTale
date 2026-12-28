package pl.rynekklikacz;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.util.Formatting;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.screen.slot.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.text.Style;
import net.minecraft.network.packet.c2s.play.ClickSlotC2SPacket;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.sound.SoundEvents;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.TextColor;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.DataComponentTypes;
import pl.rynekklikacz.gui.Draw;
import pl.rynekklikacz.mixin.HandledScreenAccessor;

public final class Sortowanie {
   private static final String ZNACZNIKI = "»›>►▶➤➜➥→✔✓●⬤◆✦★•";
   private static long ostrzezenieDo;
   private static long okDo;
   private static int proby;
   private static long klikT;
   private static int syncPrzy;
   private static int podpisPrzy;

   private Sortowanie() {
   }

   private static Slot slot(MinecraftClient mc) {
      if (mc.player == null) {
         return null;
      } else {
         ScreenHandler h = mc.player.currentScreenHandler;
         int i = h.slots.size() - 37;
         return i < 0 ? null : h.getSlot(i);
      }
   }

   public static void start(MinecraftClient mc) {
      Slot s = slot(mc);
      zrzut(s == null ? ItemStack.EMPTY : s.getStack());
      ostrzezenieDo = 0L;
      proby = 0;
   }

   public static boolean ustawia() {
      return proby > 0;
   }

   public static String status() {
      if (proby > 0 && System.currentTimeMillis() - klikT > 3000L) {
         proby = 0;
      }

      if (proby > 0) {
         return "§eUstawiam sortowanie na Najnowsze · klik " + proby;
      } else {
         return System.currentTimeMillis() < okDo ? "§a✔ Sortowanie: Najnowsze" : "";
      }
   }

   static boolean naprawia(MinecraftClient mc) {
      Slot s = slot(mc);
      ClientPlayNetworkHandler net = mc.getNetworkHandler();
      if (s != null && net != null) {
         long t = System.currentTimeMillis();
         if (proby > 0 && t - klikT > 3000L) {
            proby = 0;
         }

         Boolean n = najnowsze(s.getStack());
         if (Boolean.TRUE.equals(n)) {
            if (proby > 0) {
               proby = 0;
               okDo = t + 2500L;
            }

            return false;
         } else if (n == null) {
            return proby > 0 && t - klikT < 400L;
         } else {
            ScreenHandler h = mc.player.currentScreenHandler;
            boolean zmienione = h.syncId != syncPrzy || ItemStack.hashCode(s.getStack()) != podpisPrzy;
            if (proby <= 0 || t - klikT >= 60L && (zmienione || t - klikT >= 400L)) {
               if (proby >= 8) {
                  proby = 0;
                  Klikacz.stop();
                  Skanowanie.stop();
                  ostrzezenieDo = t + 10000L;
                  mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7F));
                  return true;
               } else {
                  syncPrzy = h.syncId;
                  podpisPrzy = ItemStack.hashCode(s.getStack());
                  klikT = t;
                  proby++;
                  net.sendPacket(
                     new ClickSlotC2SPacket(h.syncId, h.getRevision(), s.id, 0, SlotActionType.PICKUP, ItemStack.EMPTY, new Int2ObjectOpenHashMap())
                  );
                  return true;
               }
            } else {
               return true;
            }
         }
      } else {
         return false;
      }
   }

   private static String czysty(Text t) {
      return Formatting.strip(t.getString()).trim().toLowerCase(Locale.ROOT);
   }

   private static TextColor kolor(Text t) {
      String s = t.getString();
      int i = s.indexOf(167);
      if (i >= 0 && i + 1 < s.length()) {
         Formatting f = Formatting.byCode(s.charAt(i + 1));
         if (f != null && f.isColor()) {
            return TextColor.fromFormatting(f);
         }
      }

      TextColor[] k = new TextColor[]{null};
      t.visit((styl, tekst) -> {
         if (!tekst.isBlank()) {
            k[0] = styl.getColor();
            return Optional.of(Boolean.TRUE);
         } else {
            return Optional.empty();
         }
      }, Style.EMPTY);
      return k[0];
   }

   private static boolean znacznik(String s) {
      return !s.isEmpty() && "»›>►▶➤➜➥→✔✓●⬤◆✦★•".indexOf(s.charAt(0)) >= 0;
   }

   static Boolean najnowsze(ItemStack st) {
      if (st.isEmpty()) {
         return null;
      } else {
         String nazwa = czysty(st.getName());
         LoreComponent lore = (LoreComponent)st.get(DataComponentTypes.LORE);
         List<Text> linie = new ArrayList<>();
         if (lore != null) {
            for (Text t : lore.lines()) {
               if (!czysty(t).isEmpty()) {
                  linie.add(t);
               }
            }
         }

         int n = -1;

         for (int i = 0; i < linie.size(); i++) {
            if (czysty(linie.get(i)).contains("najnowsz")) {
               n = i;
            }
         }

         if (n < 0) {
            if (nazwa.contains("najnowsz")) {
               return true;
            } else if (nazwa.contains("sort")) {
               return false;
            } else {
               for (Text tx : linie) {
                  if (czysty(tx).contains("sort")) {
                     return false;
                  }
               }

               return null;
            }
         } else if (nazwa.contains("najnowsz")) {
            return true;
         } else {
            for (Text txx : linie) {
               String s = czysty(txx);
               if (s.matches(".*(aktualn|obecn|wybran|teraz).*") && s.contains(":")) {
                  return s.contains("najnowsz");
               }
            }

            int od = n;
            int doo = n;

            while (od > 0 && opcja(czysty(linie.get(od - 1)))) {
               od--;
            }

            while (doo < linie.size() - 1 && opcja(czysty(linie.get(doo + 1)))) {
               doo++;
            }

            if (doo == od) {
               return null;
            } else {
               int zn = 0;

               for (int ix = od; ix <= doo; ix++) {
                  if (znacznik(czysty(linie.get(ix)))) {
                     zn++;
                  }
               }

               if (zn > 0 && zn <= doo - od) {
                  return znacznik(czysty(linie.get(n)));
               } else {
                  TextColor kn = kolor(linie.get(n));
                  int takie = 0;
                  int inne = 0;
                  TextColor wspolny = null;
                  boolean jedenWspolny = true;

                  for (int ixx = od; ixx <= doo; ixx++) {
                     if (ixx != n) {
                        TextColor k = kolor(linie.get(ixx));
                        if (Objects.equals(k, kn)) {
                           takie++;
                        } else {
                           inne++;
                           if (wspolny == null) {
                              wspolny = k;
                           } else if (!wspolny.equals(k)) {
                              jedenWspolny = false;
                           }
                        }
                     }
                  }

                  if (takie == 0 && inne > 0 && jedenWspolny) {
                     return true;
                  } else {
                     return takie > 0 && inne == 1 ? false : null;
                  }
               }
            }
         }
      }
   }

   private static boolean opcja(String s) {
      if (znacznik(s)) {
         s = s.substring(1).trim();
      }

      return !s.isEmpty() && s.split("\\s+").length <= 4 && !s.contains("klik") && !s.contains(":");
   }

   private static void zrzut(ItemStack st) {
      try {
         StringBuilder b = new StringBuilder(st.getName().getString()).append('\n');
         LoreComponent lore = (LoreComponent)st.get(DataComponentTypes.LORE);
         if (lore != null) {
            for (Text t : lore.lines()) {
               b.append(t.getString()).append("   [").append(kolor(t)).append("]\n");
            }
         }

         b.append("-> ").append(najnowsze(st)).append('\n');
         Path p = FabricLoader.getInstance().getGameDir().resolve("rynekklikacz").resolve("sortowanie.txt");
         Files.createDirectories(p.getParent());
         Files.writeString(p, b.toString(), StandardCharsets.UTF_8);
      } catch (Exception var5) {
      }
   }

   public static void rysuj(MinecraftClient mc, Screen screen, DrawContext ctx) {
      long t = System.currentTimeMillis();
      HandledScreenAccessor a = (HandledScreenAccessor)screen;
      if (t < ostrzezenieDo) {
         Slot s = slot(mc);
         if (s == null) {
            return;
         }

         if (!Boolean.FALSE.equals(najnowsze(s.getStack()))) {
            ostrzezenieDo = 0L;
            okDo = t + 2500L;
            return;
         }

         int sx = a.rynekklikacz$getX() + s.x;
         int sy = a.rynekklikacz$getY() + s.y;
         float puls = (float)(0.5 + 0.5 * Math.sin(t / 130.0));
         int kol = Draw.mix(-865972, -1090725, puls);
         ctx.getMatrices().push();
         ctx.getMatrices().translate(0.0F, 0.0F, 400.0F);
         ctx.fill(sx - 2, sy - 2, sx + 18, sy, kol);
         ctx.fill(sx - 2, sy + 16, sx + 18, sy + 18, kol);
         ctx.fill(sx - 2, sy, sx, sy + 16, kol);
         ctx.fill(sx + 16, sy, sx + 18, sy + 16, kol);
         ctx.fill(sx, sy, sx + 16, sy + 16, Draw.alpha(kol, 48));
         int bob = (int)Math.round(Math.abs(Math.sin(t / 160.0)) * 6.0);
         int tx = sx + 20 + bob;
         int ty = sy + 8;

         for (int i = 0; i < 8; i++) {
            ctx.fill(tx + i - 1, ty - i - 1, tx + i + 2, ty + i + 2, -16777216);
         }

         ctx.fill(tx + 7, ty - 4, tx + 21, ty + 5, -16777216);

         for (int i = 0; i < 8; i++) {
            ctx.fill(tx + i, ty - i, tx + i + 1, ty + i + 1, kol);
         }

         ctx.fill(tx + 8, ty - 3, tx + 20, ty + 4, kol);
         String l1 = "Nie mogę ustawić sortowania na Najnowsze!";
         String l2 = "Ustaw ręcznie na ostatnim slocie";
         String l3 = "Klikacz zatrzymany, potem daj Start";
         int w = Math.max(mc.textRenderer.getWidth(l1), Math.max(mc.textRenderer.getWidth(l2), mc.textRenderer.getWidth(l3))) + 14;
         int h = 42;
         int bx = sx + 50;
         int by = sy + 8 - h / 2;
         if (bx + w > screen.width - 4) {
            bx = Math.max(4, screen.width - 4 - w);
            by = sy + 26;
         }

         Draw.shadow(ctx, bx, by, w, h);
         Draw.box(ctx, bx, by, w, h, -15657959, kol);
         ctx.fill(bx + 1, by + 1, bx + 3, by + h - 1, kol);
         ctx.drawText(mc.textRenderer, l1, bx + 8, by + 6, -865972, false);
         ctx.drawText(mc.textRenderer, l2, bx + 8, by + 18, -1512205, false);
         ctx.drawText(mc.textRenderer, l3, bx + 8, by + 29, -7629657, false);
         ctx.getMatrices().pop();
      }
   }
}
