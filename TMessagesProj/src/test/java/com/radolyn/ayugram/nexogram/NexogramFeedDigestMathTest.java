package com.radolyn.ayugram.nexogram;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static com.radolyn.ayugram.nexogram.NexogramFeedDigestMath.*;

public class NexogramFeedDigestMathTest {
    private Post post(int channel, int date, String text) {
        return new Post(channel, date, date, "Источник " + channel, text, null, "");
    }

    @Test public void mergesAndOrdersSources() {
        List<Post> posts = Arrays.asList(post(1,1,"старое"),post(2,4,"Вышел отчёт! 🔥 https://t.me/news"),
                post(1,3,"вышел отчет"),post(2,2,"Вышел отчёт"),post(3,5,"Новая статья"));
        List<Card> cards = group(posts,2,true);
        assertEquals(2,cards.size());
        assertEquals(5,cards.get(0).first.date);
        assertEquals(4,cards.get(1).first.date);
        assertEquals(2,cards.get(1).sources.size());
        assertEquals(1,search(cards,"ИСТОЧНИК 1").size());
    }

    @Test public void thresholdAndShortHeadlines() {
        String a = "город открыл новый парк на берегу реки сегодня";
        String b = a + " утром";
        String c = "город открыл новый парк в центре Москвы";
        assertTrue(similarity(shingles(a),shingles(b)) >= THRESHOLD);
        assertTrue(similarity(shingles(a),shingles(c)) < THRESHOLD);
        assertEquals(4,group(Arrays.asList(post(1,1,a),post(2,2,b),post(3,3,c),
                post(4,4,"Цена 20"),post(5,5,"Цена 21")),0,false).size());
    }

    @Test public void adsToggleBeforeMerging() {
        for (String ad : new String[]{"Реклама.", "erid: ABC", "ПРОМОКОД скидка", "t.me/bot?start=12",
                "https://example.org/?ref=2"}) assertTrue(ad, advertising(ad));
        assertFalse(advertising("Новости https://site.org/?utm_source=reader"));
        List<Post> posts = Arrays.asList(post(1,1,"Новости"),post(2,2,"Новости https://site.org/?ref=2"));
        assertEquals(1,group(posts,0,true).get(0).sources.size());
        assertEquals(2,group(posts,0,false).get(0).sources.size());
    }

    @Test public void repostOriginAndEmptyKeys() {
        List<Post> posts = Arrays.asList(new Post(2,3,4,"a","Коротко","5:2",""),
                new Post(3,4,5,"b","С комментариями","5:2",""),post(4,6,"https://a"),post(5,7,"https://b"));
        assertEquals(3,group(posts,0,true).size());
        assertTrue(group(posts,8,true).isEmpty());
    }

    @Test public void searchChoosesTheActualMatchingPostAndSortsByItsDate() {
        List<Card> cards = group(Arrays.asList(post(1,1,"Открыли центр"),
                post(2,7,"Открыли центр!"), post(1,3,"Построили дом")),0,false);
        List<Card> hits = search(cards,"ИСТОЧНИК 1");
        assertEquals(2,hits.size());
        assertEquals(3,hits.get(0).first.id);
        assertEquals(1,hits.get(1).first.channel);
        assertEquals(1,hits.get(1).first.id);
        assertEquals(2,hits.get(1).sources.size());
        assertEquals(2,cards.get(0).first.channel);
        assertEquals(1,search(cards,"центр",1).get(0).first.id);
        assertTrue(search(cards,"центр",99).isEmpty());
        assertTrue(search(cards,"Источник 2",1).isEmpty());
    }

    @Test public void findsEarlierVersionEvenWithinOneChannel() {
        List<Card> cards = group(Arrays.asList(new Post(2,10,10,"Лента","Отчёт за год","4:8",""),
                new Post(2,11,11,"Лента","Итоги года","4:8","")),0,true);
        assertEquals(1,cards.size());
        Card result = search(cards,"  ОТЧЕТ  ").get(0);
        assertEquals(10,result.first.id);
        assertEquals(10,result.sources.get(2L).id);
        assertEquals(11,cards.get(0).first.id);
        assertEquals(1,cards.get(0).sources.size());
        assertEquals(2,cards.get(0).posts.size());
    }

    @Test public void conflictingFactsAreNotReposts() {
        String base = "С сегодняшнего дня на всех станциях нашего города стоимость проезда составит ";
        String tail = " рублей по новой тарифной сетке перевозчика. Подписаться на канал";
        assertEquals(2,group(Arrays.asList(post(1,1,base+"65"+tail),post(2,2,base+"75"+tail)),0,true).size());
        assertEquals(2,group(Arrays.asList(post(1,1,base+"-12"+tail),post(2,2,base+"12"+tail)),0,true).size());
        assertEquals(2,group(Arrays.asList(post(1,1,base+"не больше"+tail),post(2,2,base+"больше"+tail)),0,true).size());
        assertEquals(1,group(Arrays.asList(post(1,1,base+"65"+tail+" https://t.me/news/7"),
                post(2,2,base+"65"+tail+" https://t.me/news/23")),0,true).size());
    }

    @Test public void filterHandlesHiddenReferralsWithoutDroppingEditorialMentions() {
        assertFalse(advertising("Как устроена реклама в интернете"));
        assertFalse(advertising("Реклама в Telegram подорожала на 20%"));
        assertTrue(advertising("Новинка\n#реклама"));
        assertTrue(advertising("Новости. Реклама. ООО Ромашка"));
        assertFalse(advertising("https://example.org/talk?start=30&utm_source=feed"));
        assertTrue(advertising("https://t.me/shop?startapp=promo"));
        List<Post> posts = Arrays.asList(post(1,4,"Обычный пост"),
                new Post(2,5,5,"x","Ссылка в тексте",null,"https://myshop.ru/?ref=12"),
                post(1,2,"Старый пост"), post(3,3,"Обычный пост"));
        Digest result = digest(posts,3,true);
        assertEquals(1,result.hiddenAds);
        assertEquals(1,result.duplicates);
        assertEquals(1,result.cards.size());
        assertEquals(4,result.cards.get(0).first.id);
        assertEquals(0,digest(posts,3,false).hiddenAds);
    }

    @Test public void summaryOnlyUsesVisibleSharableSourcesAndNeverSplitsEmoji() {
        Post restricted = new Post(1,1,12,"Закрыто","Не отправлять",null,"",true);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 599; i++) text.append("я");
        Post allowed = post(2,11,text + "🚀");
        List<Card> mixed = group(Arrays.asList(restricted,allowed,post(3,10,"Новая история")),0,false);
        List<Post> selected = forSummary(mixed);
        assertEquals(2,selected.size());
        assertSame(allowed,selected.get(0));
        String prompt = prompt(selected);
        assertFalse(prompt.contains("Закрыто"));
        assertFalse(prompt.contains("Не отправлять"));
        assertFalse(prompt.contains("\ud83d"));
        assertTrue(prompt.contains("Новая история"));
        assertTrue(forSummary(search(mixed,"",1)).isEmpty());
        List<Post> many = new ArrayList<>();
        for (int i = 0; i < 55; i++) many.add(post(1,i,"Заметка " + i));
        assertEquals(30,forSummary(group(many,0,true)).size());
    }

    @Test public void candidateIndexMatchesExhaustiveScoringWithRepeatedWords() {
        Random random = new Random(23);
        String[] tokens = "карта спутник много рынок часы дорога письмо работа техника выставка парк люди сегодня вчера город утро музей день концерт лес дом".split(" ");
        for (int i=0; i<200; i++) {
            List<String> words = new ArrayList<>();
            for (int j=0; j<8+random.nextInt(50); j++) words.add(tokens[random.nextInt(tokens.length)]);
            String a = String.join(" ",words);
            for (int j=0; j<random.nextInt(6); j++) words.set(random.nextInt(words.size()),tokens[random.nextInt(tokens.length)]);
            String b = String.join(" ",words);
            double expected = slowScore(a,b);
            assertEquals(expected,similarity(shingles(a),shingles(b)),.0000001);
            assertEquals(expected >= THRESHOLD ? 1 : 2,group(Arrays.asList(post(1,1,a),post(2,2,b)),0,false).size());
        }
    }

    private static double slowScore(String a, String b) {
        Set<String> x = pairs(a), y = pairs(b);
        int total = x.size() + y.size();
        x.retainAll(y);
        return (double)x.size()/(total - x.size());
    }

    private static Set<String> pairs(String s) {
        Set<String> out = new HashSet<>();
        String[] words = s.split(" ");
        for (int i=1;i<words.length;i++) out.add(words[i-1]+" "+words[i]);
        return out;
    }

    @Test public void searchPreviewStartsNearHitAndKeepsEmojiIntact() {
        StringBuilder text = new StringBuilder("Начало\n");
        for (int i=0; i<316; i++) text.append("яя");
        text.append("🔥 конец\nЦель найдена");
        assertEquals("…Цель найдена", excerpt(text.toString(), "цель"));
        String teaser = excerpt(text.toString(), "");
        assertTrue(teaser.endsWith("…"));
        assertFalse(Character.isHighSurrogate(teaser.charAt(teaser.length()-2)));
        assertEquals("Привет",excerpt("Привет",""));
    }

    @Test public void countersAgreeWithVisibleGroupingAndRussianPlurals() {
        assertTrue(singular(21));
        assertFalse(singular(11));
        assertFalse(singular(111));
        Digest result = digest(Arrays.asList(post(1,1,"a"),post(2,2,"a"),post(2,3,"в"),post(3,4,"#реклама")),0,true);
        String status = statistics(result, true);
        assertTrue(status.contains("2 новости"));
        assertTrue(status.contains("1 повтор"));
        assertTrue(status.contains("Скрыто по фильтру 1"));
        assertTrue(status.contains("2 000"));
    }

    @Test public void exactJaccardCutoffIsInclusive() {
        StringBuilder base = new StringBuilder("начало");
        for (char ch='а'; ch<'а'+18; ch++) base.append(' ').append(ch);
        String extra = base + " один два три четыре пять шесть семь";
        assertEquals(.72,similarity(shingles(base.toString()),shingles(extra)),.000001);
        assertEquals(1,group(Arrays.asList(post(1,1,base.toString()),post(2,2,extra)),0,true).size());
        assertEquals(2,group(Arrays.asList(post(1,1,base.toString()),post(2,2,extra+" восемь")),0,true).size());
    }
}
