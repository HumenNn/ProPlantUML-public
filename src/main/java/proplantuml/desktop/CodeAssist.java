package proplantuml.desktop;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import proplantuml.core.Source;

final class CodeAssist {
    private static final Pattern DECLARATION=Pattern.compile(
            "(?m)^\\h*(?:actor|participant|boundary|control|entity|database|queue|collections|component|class|interface|rectangle|node|cloud|usecase|object|artifact|package)\\h+(?:\"[^\"\\n]*\"\\h+as\\h+)?([A-Za-z_][A-Za-z0-9_]*)\\h*$");
    private static final Pattern ALIAS=Pattern.compile("(?m)^[^'\\n]*?\\has\\h+([A-Za-z_][A-Za-z0-9_]*)\\h*$");

    record Completion(int start,Map<String,String> items){}
    static Completion suggestions(String source,int caret){
        int start=caret;
        while(start>0){
            char c=source.charAt(start-1);
            if(!Character.isLetterOrDigit(c)&&c!='_'&&c!='@')break;
            start--;
        }
        String prefix=source.substring(start,caret);
        String indent=source.substring(source.lastIndexOf('\n',start-1)+1,start);
        var options=new LinkedHashMap<String,String>();
        if(indent.isBlank()){
            options.put("if … endif","if (Условие?) then (да)\n  :Действие;\nelse (нет)\n  :Альтернатива;\nendif");
            options.put("while … endwhile","while (Продолжить?) is (да)\n  :Действие;\nendwhile (нет)");
            options.put("fork … end fork","fork\n  :Действие;\nfork again\n  :Второе действие;\nend fork");
            for(String type:new String[]{"alt","opt","loop","par"})
                options.put(type+" … end",type+" Условие\n  "+(type.equals("alt")||type.equals("par")?"\nelse Ветка\n  ":"")+"\nend");
            for(String word:new String[]{"@startuml","@enduml","start","stop","allowmixing","actor","participant",
                    "database","queue","component","class","interface","rectangle","usecase","else","endif","end"})
                options.put(word,word);
            options.replaceAll((key,value)->value.replace("\n","\n"+indent));
        }
        for(var pattern:new Pattern[]{DECLARATION,ALIAS}){
            var matcher=pattern.matcher(source);
            while(matcher.find()){
                String alias=matcher.group(1);
                if(alias.regionMatches(true,0,prefix,0,prefix.length()))options.putIfAbsent(alias,alias);
                if(options.size()>=80)break;
            }
        }
        options.keySet().removeIf(key->!key.regionMatches(true,0,prefix,0,prefix.length()));
        return new Completion(start,options);
    }

    record Replacement(String text,int count){}
    static Replacement replaceAll(String text,String term,String value){
        if(term.isEmpty())return new Replacement(text,0);
        int start=0,count=0;
        var result=new StringBuilder();
        for(int pos;(pos=text.indexOf(term,start))>=0;){
            if((long)result.length()+pos-start+value.length()>Source.MAX_CHARS)
                throw new IllegalArgumentException("Слишком большой документ");
            result.append(text,start,pos).append(value);
            start=pos+term.length();
            count++;
        }
        result.append(text,start,text.length());
        String next=result.toString();
        if(next.length()>Source.MAX_CHARS||!Source.fits(next,Source.MAX_LINES,0,0))
            throw new IllegalArgumentException("Превышен размер документа или строки");
        return new Replacement(next,count);
    }
}
