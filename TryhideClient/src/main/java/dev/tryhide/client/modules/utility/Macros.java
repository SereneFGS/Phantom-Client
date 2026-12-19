package dev.tryhide.client.modules.utility;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;

/** Schaltet die Makros ein. Befehle: /makro add <Taste> <Text>, /makro remove <Taste>, /makro list */
public class Macros extends Module {
	public Macros() {
		super("Makros", "Taste drücken = Nachricht oder Befehl senden. /makro add <Taste> <Text>", Category.UTILITY);
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}
}
