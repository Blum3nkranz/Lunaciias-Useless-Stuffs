package dev.sanctuaryorbs.fontengine.text;

import dev.sanctuaryorbs.FontSizing;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import java.util.ArrayList;

/** Supplies grapheme sizes when another mod uses vanilla's per-code-point text builder. */
public final class GlyphScaleContext {
    public record Context(float scale,int base){}
    private record CharacterEntry(int index,int offset,Style style,int codePoint){}
    private static final ThreadLocal<Context> CURRENT=new ThreadLocal<>();
    public static Context current(){return CURRENT.get();}
    public static boolean visit(FormattedCharSequence text,FormattedCharSink sink){
        if(FontSizing.isDefault())return text.accept(sink);
        boolean simple=text.accept((index,style,cp)->{
            int type=Character.getType(cp);
            return type!=Character.NON_SPACING_MARK&&type!=Character.COMBINING_SPACING_MARK&&type!=Character.ENCLOSING_MARK&&cp!=0x200d;
        });
        if(simple)return text.accept(sink);
        var chars=new StringBuilder();var entries=new ArrayList<CharacterEntry>();
        text.accept((index,style,cp)->{entries.add(new CharacterEntry(index,chars.length(),style,cp));chars.appendCodePoint(cp);return true;});
        char[] buffer=chars.toString().toCharArray();var runs=FontSizing.runs(buffer,0,buffer.length);
        Context previous=CURRENT.get();int run=0,base=0;
        try{
            for(var entry:entries){
                while(entry.offset>=runs.get(run).limit())run++;
                int type=Character.getType(entry.codePoint);
                if(type!=Character.NON_SPACING_MARK&&type!=Character.COMBINING_SPACING_MARK&&type!=Character.ENCLOSING_MARK)base=entry.codePoint;
                CURRENT.set(new Context(runs.get(run).scale(),base));
                if(!sink.accept(entry.index,entry.style,entry.codePoint))return false;
            }
            return true;
        }finally{if(previous==null)CURRENT.remove();else CURRENT.set(previous);}
    }
}
