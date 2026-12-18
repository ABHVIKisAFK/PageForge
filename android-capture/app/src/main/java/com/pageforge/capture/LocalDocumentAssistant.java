package com.pageforge.capture;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deterministic on-device retrieval. Returns source sentences, never generated facts. */
final class LocalDocumentAssistant {
    private static final Pattern PAGE_SPLIT=Pattern.compile("(?=\\[Page\\s+\\d+\\])",Pattern.CASE_INSENSITIVE);
    private static final Pattern PAGE_LABEL=Pattern.compile("^\\s*(\\[Page\\s+\\d+\\])",Pattern.CASE_INSENSITIVE);
    private static final Pattern SENTENCE_SPLIT=Pattern.compile("(?<=[.!?])\\s+|\\n+");
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{N}]{2,}");
    private static final Set<String> STOP_WORDS=new HashSet<>(Arrays.asList(
        "a","an","and","are","as","at","be","been","but","by","can","could","did","do","does",
        "for","from","had","has","have","how","i","in","into","is","it","its","may","me","might",
        "of","on","or","our","please","should","that","the","their","them","there","these","this",
        "those","to","was","we","were","what","when","where","which","who","why","will","with",
        "would","you","your","about","explain","tell","find","give","show","describe"
    ));

    private LocalDocumentAssistant() {}

    static String answer(String document,String question) {
        Set<String> queryTerms=terms(question);
        if(queryTerms.isEmpty())return "Please use a more specific question with meaningful keywords.";
        String[] pages=PAGE_SPLIT.split(document);
        List<Passage> ranked=new ArrayList<>();
        for(String page:pages) {
            Matcher labelMatch=PAGE_LABEL.matcher(page);
            String label=labelMatch.find()?" "+labelMatch.group(1):"Page reference unavailable";
            String content=labelMatch.find(0)?page.substring(labelMatch.end()):page;
            for(String raw:SENTENCE_SPLIT.split(content)) {
                String sentence=raw.trim();
                if(sentence.length()<25)continue;
                Set<String> sentenceTerms=terms(sentence);
                int overlap=0;
                for(String term:queryTerms)if(sentenceTerms.contains(term))overlap++;
                if(overlap==0)continue;
                double score=(double)overlap/Math.sqrt(Math.max(1,sentenceTerms.size()));
                ranked.add(new Passage(label.trim(),sentence,score));
            }
        }
        if(ranked.isEmpty())
            return "I couldn't find a clear matching passage in the extracted text. Try a specific keyword or phrase that appears in the document. No answer has been guessed.";
        Collections.sort(ranked,Comparator.comparingDouble((Passage p)->p.score).reversed());
        LinkedHashSet<String> output=new LinkedHashSet<>();
        for(Passage passage:ranked) {
            output.add("["+passage.label+"] "+passage.text);
            if(output.size()==5)break;
        }
        StringBuilder result=new StringBuilder("Best matching passages from your document:\n\n");
        int index=0;
        for(String item:output) {
            if(index++>0)result.append("\n\n");
            result.append("• ").append(item);
        }
        result.append("\n\nThese are verbatim OCR excerpts ranked by keyword overlap, not AI-generated conclusions. Check the cited page in the original document.");
        return result.toString();
    }

    private static Set<String> terms(String value) {
        Set<String> result=new LinkedHashSet<>();
        Matcher matcher=WORD.matcher(value.toLowerCase(Locale.ROOT));
        while(matcher.find()) {
            String word=matcher.group();
            if(!STOP_WORDS.contains(word))result.add(word);
        }
        return result;
    }

    private static final class Passage {
        final String label,text;final double score;
        Passage(String label,String text,double score){this.label=label;this.text=text;this.score=score;}
    }
}