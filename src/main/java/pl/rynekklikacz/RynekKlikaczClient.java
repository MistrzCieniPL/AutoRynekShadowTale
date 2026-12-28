package pl.rynekklikacz;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.ClientStopping;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.Game;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.Chat;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterRender;
import net.minecraft.text.Text;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.util.InputUtil.Type;
import pl.rynekklikacz.gui.BazaScreen;
import pl.rynekklikacz.mixin.HandledScreenAccessor;

public class RynekKlikaczClient implements ClientModInitializer {
   public static KeyBinding baza;

   public void onInitializeClient() {
      baza = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.rynekklikacz.baza", Type.KEYSYM, 88, "category.rynekklikacz"));
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)client -> {
         while (baza.wasPressed()) {
            if (client.currentScreen == null) {
               client.setScreen(new BazaScreen());
            }
         }

         Skaner.skanuj(client);
         Snajper.tick(client);
         Wystawiacz.tick(client);
         Skaner.tick();
         Pilnuj.tick(client);
      });
      ScreenEvents.AFTER_INIT
         .register(
            (AfterInit)(client, screen, w, h) -> {
               if (screen instanceof HandledScreen) {
                  ScreenEvents.afterRender(screen).register((AfterRender)(s, ctx, mx, my, delta) -> Snajper.tick(client));
               }

               if (Klikacz.rynek(screen)) {
                  HandledScreenAccessor a = (HandledScreenAccessor)screen;
                  int x = a.rynekklikacz$getX();
                  int y = Math.max(2, a.rynekklikacz$getY() - 22);
                  ButtonWidget start = ButtonWidget.builder(Text.literal("Start"), b -> {
                     Sortowanie.start(client);
                     Klikacz.start();
                  }).dimensions(x, y, 50, 20).build();
                  ButtonWidget stop = ButtonWidget.builder(Text.literal("Stop"), b -> {
                     Klikacz.stop();
                     Snajper.stop();
                     Skanowanie.stop();
                     Pilnuj.stop();
                  }).dimensions(x + 54, y, 50, 20).build();
                  ButtonWidget skanuj = ButtonWidget.builder(Text.literal("Skanuj"), b -> Skanowanie.start())
                     .dimensions(x + 108, y, 50, 20)
                     .build();
                  Screens.getButtons(screen).add(start);
                  Screens.getButtons(screen).add(stop);
                  Screens.getButtons(screen).add(skanuj);
                  ScreenEvents.afterRender(screen)
                     .register(
                        (AfterRender)(s, ctx, mx, my, delta) -> {
                           Skaner.skanuj(client);
                           start.active = !Klikacz.dziala();
                           stop.active = Klikacz.dziala() || Skanowanie.dziala();
                           skanuj.active = !Skanowanie.dziala();
                           String txt = (
                                 !Skanowanie.dziala() && (Skanowanie.status().isEmpty() || Klikacz.dziala())
                                    ? (
                                       Klikacz.dziala()
                                          ? "§aSkanuje · " + Klikacz.czasCyklu() + " ms §8(L " + Klikacz.lewe() + " · P " + Klikacz.prawe() + ")"
                                          : "§7Zatrzymany"
                                    )
                                    : Skanowanie.status()
                              )
                              + " §8| §7Baza: §f"
                              + Skaner.ile();
                           if (!Snajper.cele().isEmpty()) {
                              txt = txt + " §8| §6Snajper: §f" + Snajper.cele().size() + (Snajper.kupione() > 0 ? " §8· §akupiono " + Snajper.kupione() : "");
                           }

                           ctx.drawTextWithShadow(client.textRenderer, txt, x + 164, y + 6, -1);
                           if (!Sortowanie.status().isEmpty()) {
                              ctx.drawTextWithShadow(client.textRenderer, Sortowanie.status(), x, y - 11, -1);
                           } else if (!Snajper.status.isEmpty() && Klikacz.dziala()) {
                              ctx.drawTextWithShadow(client.textRenderer, (Snajper.zajety() ? "§e" : "§7") + Snajper.status, x, y - 11, -1);
                           }

                           Sortowanie.rysuj(client, s, ctx);
                        }
                     );
               }
            }
         );
      ClientReceiveMessageEvents.GAME.register((Game)(message, overlay) -> {
         Snajper.czat(message);
         Sprzedaze.komunikat(message, false);
         Limit.czat(message);
      });
      ClientReceiveMessageEvents.CHAT.register((Chat)(message, signedMessage, sender, params, timestamp) -> {
         Snajper.czat(message);
         Sprzedaze.komunikat(message, false);
         Limit.czat(message);
      });
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> {
         Klikacz.stop();
         Snajper.stop();
         Skanowanie.stop();
         Skaner.zapisz();
         Historia.zapisz();
      });
      ClientLifecycleEvents.CLIENT_STOPPING.register((ClientStopping)client -> {
         Skaner.zapiszTeraz();
         Historia.zapiszTeraz();
      });
   }
}
