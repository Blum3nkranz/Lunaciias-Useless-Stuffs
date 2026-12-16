package dev.sanctuaryorbs.itemlist;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

/** Independent reader for the MIT NEU-REPO data format; no neurepoparser dependency. */
public final class NeuData {
    public enum Kind { CRAFTING, FORGE, NPC_SHOP, KAT }
    public record Ingredient(String id,double amount) {
        public static Ingredient of(String text) {
            if(text==null||text.isBlank())return new Ingredient("",0);
            int colon=text.lastIndexOf(':');
            if(colon>0)try{return new Ingredient(text.substring(0,colon),Double.parseDouble(text.substring(colon+1)));}catch(NumberFormatException ignored){}
            return new Ingredient(text,1);
        }
    }
    public record Recipe(Kind kind,List<Ingredient> inputs,Ingredient output,String text,int seconds,String representative) {}
    public record Item(String id,JsonObject json) {}
    public final Map<String,Item> items;
    public final List<Recipe> recipes;
    public final Map<String,List<Recipe>> recipesByOutput,usagesByInput;
    public final Map<String,String> overlays;
    public final Map<String,String> shardIdsByName;
    public final JsonObject parents,petNumbers;
    public final int skipped;
    private NeuData(Map<String,Item> items,List<Recipe> recipes,Map<String,String> overlays,JsonObject parents,JsonObject pets,int skipped) {
        this.items=Collections.unmodifiableMap(new LinkedHashMap<>(items));this.recipes=List.copyOf(recipes);
        this.overlays=Map.copyOf(overlays);this.parents=parents;this.petNumbers=pets;this.skipped=skipped;
        var shards=new HashMap<String,String>();
        for(var item:items.values())if(item.id().startsWith("ATTRIBUTE_SHARD_"))shards.put(shardName(text(item.json(),"displayname","")),item.id());
        shardIdsByName=Map.copyOf(shards);
        var outputs=new HashMap<String,List<Recipe>>();var inputs=new HashMap<String,List<Recipe>>();
        for(var recipe:recipes){outputs.computeIfAbsent(recipe.output.id,k->new ArrayList<>()).add(recipe);
            for(String id:recipe.inputs.stream().map(Ingredient::id).filter(s->!s.isEmpty()).distinct().toList())inputs.computeIfAbsent(id,k->new ArrayList<>()).add(recipe);}
        outputs.replaceAll((k,v)->List.copyOf(v));inputs.replaceAll((k,v)->List.copyOf(v));
        recipesByOutput=Map.copyOf(outputs);usagesByInput=Map.copyOf(inputs);
    }
    public static NeuData readZip(Path path)throws IOException {
        var items=new TreeMap<String,Item>();var recipes=new ArrayList<Recipe>();var overlays=new HashMap<String,String>();
        var parents=new JsonObject();var pets=new JsonObject();int skipped=0;
        try(var zip=new ZipFile(path.toFile())) {
            var entries=zip.entries();while(entries.hasMoreElements()) {
                var entry=entries.nextElement();if(entry.isDirectory())continue;
                String name=entry.getName();int slash=name.indexOf('/');if(slash<0)continue;String relative=name.substring(slash+1);
                boolean item=relative.startsWith("items/")&&relative.endsWith(".json");
                // Matches Skyblocker 64fd061 StackOverlays: explicitly allows 26.2 overlays on 26.1.2.
                boolean overlay=relative.startsWith("itemsOverlay/4903/")&&relative.endsWith(".snbt");
                if(!item&&!overlay&&!relative.equals("constants/parents.json")&&!relative.equals("constants/petnums.json"))continue;
                if(entry.getSize()>8_000_000)throw new IOException("Oversized NEU entry: "+relative);
                try(var reader=new InputStreamReader(zip.getInputStream(entry),StandardCharsets.UTF_8)) {
                    if(overlay){overlays.put(relative.substring(relative.lastIndexOf('/')+1,relative.length()-5),readText(reader));continue;}
                    var json=JsonParser.parseReader(reader).getAsJsonObject();
                    if(item){String id=text(json,"internalname",relative.substring(6,relative.length()-5));items.put(id,new Item(id,json));recipes.addAll(parseRecipes(id,json));}
                    else if(relative.endsWith("parents.json"))parents=json;else pets=json;
                }catch(RuntimeException e){skipped++;}
            }
        }
        if(items.isEmpty())throw new IOException("Repository contains no readable item data");
        return new NeuData(items,recipes,overlays,parents,pets,skipped);
    }
    static String readText(Reader reader)throws IOException {var out=new StringBuilder();char[] b=new char[8192];int n;while((n=reader.read(b))>=0){out.append(b,0,n);if(out.length()>8_000_000)throw new IOException("Oversized data");}return out.toString();}
    /** Read the existing public Skyblocker data directory, without Git/network or modifying it. */
    public static NeuData readDirectory(Path root)throws IOException {
        var items=new TreeMap<String,Item>();var recipes=new ArrayList<Recipe>();var overlays=new HashMap<String,String>();int skipped=0;
        try(var files=Files.list(root.resolve("items"))){
            for(Path file:files.filter(p->Files.isRegularFile(p)&&p.toString().endsWith(".json")).sorted().toList()){
                try(var reader=Files.newBufferedReader(file)){
                    var json=JsonParser.parseString(readText(reader)).getAsJsonObject();String name=file.getFileName().toString();String id=text(json,"internalname",name.substring(0,name.length()-5));
                    items.put(id,new Item(id,json));recipes.addAll(parseRecipes(id,json));
                }catch(RuntimeException e){skipped++;}
            }
        }
        Path overlayRoot=root.resolve("itemsOverlay/4903");
        if(Files.isDirectory(overlayRoot))try(var files=Files.list(overlayRoot)){
            for(Path file:files.filter(p->Files.isRegularFile(p)&&p.toString().endsWith(".snbt")).toList())try(var reader=Files.newBufferedReader(file)){String name=file.getFileName().toString();overlays.put(name.substring(0,name.length()-5),readText(reader));}
        }
        if(items.isEmpty())throw new IOException("Repository contains no readable item data");
        return new NeuData(items,recipes,overlays,constant(root,"parents"),constant(root,"petnums"),skipped);
    }
    private static JsonObject constant(Path root,String name)throws IOException {
        Path file=root.resolve("constants/"+name+".json");if(!Files.isRegularFile(file))return new JsonObject();
        try(var reader=Files.newBufferedReader(file)){return JsonParser.parseString(readText(reader)).getAsJsonObject();}catch(RuntimeException e){throw new IOException("Invalid NEU constant "+name,e);}
    }
    public static List<Recipe> parseRecipes(String owner,JsonObject item) {
        var out=new ArrayList<Recipe>();
        if(item.has("recipe")&&item.get("recipe").isJsonObject())out.add(crafting(owner,item,item.getAsJsonObject("recipe")));
        if(item.has("recipes")&&item.get("recipes").isJsonArray())for(var value:item.getAsJsonArray("recipes")) {
            if(!value.isJsonObject())continue;var r=value.getAsJsonObject();String type=text(r,"type","");
            switch(type) {
                case "crafting" -> out.add(crafting(owner,r,r));
                case "forge" -> out.add(new Recipe(Kind.FORGE,ingredients(r,"inputs"),new Ingredient(text(r,"overrideOutputId",owner),number(r,"count",1)),text(item,"crafttext",""),(int)number(r,"duration",0),""));
                case "npc_shop" -> out.add(new Recipe(Kind.NPC_SHOP,ingredients(r,"cost"),Ingredient.of(text(r,"result","")),"",0,owner));
                case "katgrade" -> {var inputs=new ArrayList<Ingredient>();inputs.add(Ingredient.of(text(r,"input","")));inputs.addAll(ingredients(r,"items"));inputs.add(new Ingredient("SKYBLOCK_COIN",number(r,"coins",0)));
                    out.add(new Recipe(Kind.KAT,inputs,Ingredient.of(text(r,"output",owner)),"",(int)number(r,"time",0),"KAT_NPC"));}
                default -> {} // Other NEU recipe types are not represented by the reference Skyblocker plugin.
            }
        }
        return out.stream().filter(r->!r.output.id.isBlank()).toList();
    }
    private static Recipe crafting(String owner,JsonObject meta,JsonObject grid) {
        var inputs=new ArrayList<Ingredient>(9);for(char row='A';row<='C';row++)for(int col=1;col<=3;col++)inputs.add(Ingredient.of(text(grid,""+row+col,"")));
        String result=text(meta,"overrideOutputId",owner);return new Recipe(Kind.CRAFTING,inputs,new Ingredient(result,number(meta,"count",1)),text(meta,"crafttext",text(meta,"extraText","")),0,"");
    }
    private static List<Ingredient> ingredients(JsonObject o,String key){if(!o.has(key)||!o.get(key).isJsonArray())return List.of();var out=new ArrayList<Ingredient>();for(var v:o.getAsJsonArray(key))if(v.isJsonPrimitive())out.add(Ingredient.of(v.getAsString()));return out;}
    public static String text(JsonObject o,String key,String fallback){return o!=null&&o.has(key)&&o.get(key).isJsonPrimitive()?o.get(key).getAsString():fallback;}
    public static double number(JsonObject o,String key,double fallback){try{double n=o.has(key)?o.get(key).getAsDouble():fallback;return Double.isFinite(n)&&n>=0?n:fallback;}catch(RuntimeException e){return fallback;}}
    public static String shardName(String name){name=name.replaceAll("§.","");int end=name.indexOf(" Shard");if(end>=0)name=name.substring(0,end);return name.replace("BUY ","").replace("SELL ","").trim();}
}
