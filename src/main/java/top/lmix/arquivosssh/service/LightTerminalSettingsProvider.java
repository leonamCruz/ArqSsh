package top.lmix.arquivosssh.service;

import com.techsenger.jeditermfx.core.TerminalColor;
import com.techsenger.jeditermfx.core.TextStyle;
import com.techsenger.jeditermfx.ui.settings.DefaultSettingsProvider;

public final class LightTerminalSettingsProvider extends DefaultSettingsProvider {

    private static final TerminalColor FOREGROUND = TerminalColor.rgb(24, 36, 51);
    private static final TerminalColor BACKGROUND = TerminalColor.rgb(253, 254, 254);

    @Override
    public TerminalColor getDefaultForeground() {
        return FOREGROUND;
    }

    @Override
    public TerminalColor getDefaultBackground() {
        return BACKGROUND;
    }

    @Override
    public TextStyle getSelectionColor() {
        return new TextStyle(TerminalColor.rgb(24, 36, 51), TerminalColor.rgb(219, 233, 255));
    }

    @Override
    public TextStyle getHyperlinkColor() {
        return new TextStyle(TerminalColor.rgb(44, 107, 237), BACKGROUND);
    }
}
