package dev.sanctuaryorbs.fontengine;

import java.io.PrintWriter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.rendertype.*;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

/** Minecraft-facing operations required by the ported text module. */
public final class FontPlatform {
    public static final int MAX_GUI_SCALE=12;
    private static final FontPlatform INSTANCE=new FontPlatform();
    public static FontPlatform get(){return INSTANCE;}
    public static ChatFormatting getFormattingByCode(char code){return ChatFormatting.getByCode(code);}
    public RenderType createRenderType(String name,RenderSetup setup){return RenderType.create(name,setup);}
    public ScreenRectangle peekScissorStack(GuiGraphicsExtractor g){return g.scissorStack.peek();}
    public void submitGuiElementRenderState(GuiGraphicsExtractor g,GuiElementRenderState state){g.guiRenderState.addGuiElement(state);}
    public interface OnWindowResizeListener{void onWindowResize(int width,int height,int newScale,int oldScale);}
    public interface OnDebugDumpListener{void onDebugDump(PrintWriter writer);}
}
