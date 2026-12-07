package cc.social.core;

import java.util.ArrayList;
import java.util.List;

/** One notification: legacy-coloured text plus optional click buttons (each also has a plain-command fallback line). */
public final class Notice {
    public record Button(String label, String command, String hover) {
    }

    private final String text;
    private final List<Button> buttons = new ArrayList<>();

    public Notice(String text) {
        this.text = text;
    }

    public Notice button(String label, String command, String hover) {
        buttons.add(new Button(label, command, hover));
        return this;
    }

    public String text() {
        return text;
    }

    public List<Button> buttons() {
        return buttons;
    }

    /** The no-click version: the text, then the commands. */
    public String plain() {
        if (buttons.isEmpty()) {
            return text;
        }
        StringBuilder b = new StringBuilder(text).append(" &8(");
        for (int i = 0; i < buttons.size(); i++) {
            b.append(i == 0 ? "" : " &8| ").append("&e").append(buttons.get(i).command());
        }
        return b.append("&8)").toString();
    }
}
