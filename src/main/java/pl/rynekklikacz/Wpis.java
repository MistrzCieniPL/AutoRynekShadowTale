package pl.rynekklikacz;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.StringNbtReader;
import net.minecraft.client.MinecraftClient;

public class Wpis {
   public String item = "";
   public String id = "";
   public String nazwa = "";
   public List<String> enchanty = new ArrayList<>();
   public List<String> lore = new ArrayList<>();
   public int ilosc = 1;
   public long cena = -1L;
   public long pierwszy;
   public long ostatni;
   public int razy;
   public long wygasa;
   public Boolean kolorowa;
   transient String klucz;
   private transient ItemStack stack;
   private transient String tekst;

   public ItemStack stack() {
      if (this.stack == null) {
         MinecraftClient mc = MinecraftClient.getInstance();
         if (mc.world == null) {
            return new ItemStack(Items.PAPER);
         }

         this.stack = new ItemStack(Items.PAPER);

         try {
            this.stack = ItemStack.fromNbt(mc.world.getRegistryManager(), StringNbtReader.parse(this.item)).orElse(this.stack);
         } catch (Exception var3) {
         }
      }

      return this.stack;
   }

   public String grupa() {
      String k = this.id + "#" + this.nazwa;
      return this.kolorowa() ? k : k + "#" + String.join("|", this.enchanty);
   }

   public boolean aktywna(long teraz) {
      if (teraz - this.ostatni > 86400000L) {
         return false;
      } else {
         return this.wygasa == 0L ? teraz - this.ostatni < 21600000L : this.wygasa > teraz;
      }
   }

   public double zaSztukeD() {
      return this.cena < 0L ? -1.0 : (double)this.cena / Math.max(1, this.ilosc);
   }

   public long zaSztuke() {
      return this.cena < 0L ? -1L : Math.round((double)this.cena / Math.max(1, this.ilosc));
   }

   public boolean kolorowa() {
      if (this.kolorowa == null) {
         if (MinecraftClient.getInstance().world == null) {
            return false;
         }

         this.kolorowa = Skaner.kolorowa(this.stack());
      }

      return this.kolorowa;
   }

   void ustaw(ItemStack s, String snbt) {
      this.stack = s;
      this.item = snbt;
      this.tekst = null;
   }

   public String tekst() {
      if (this.tekst == null) {
         this.tekst = (this.nazwa + " " + this.id + " " + String.join(" ", this.enchanty) + " " + String.join(" ", this.lore)).toLowerCase(Locale.ROOT);
      }

      return this.tekst;
   }

   Wpis kopia() {
      Wpis w = new Wpis();
      w.item = this.item;
      w.id = this.id;
      w.nazwa = this.nazwa;
      w.enchanty = this.enchanty;
      w.lore = this.lore;
      w.ilosc = this.ilosc;
      w.cena = this.cena;
      w.pierwszy = this.pierwszy;
      w.ostatni = this.ostatni;
      w.razy = this.razy;
      w.kolorowa = this.kolorowa;
      w.wygasa = this.wygasa;
      return w;
   }
}
