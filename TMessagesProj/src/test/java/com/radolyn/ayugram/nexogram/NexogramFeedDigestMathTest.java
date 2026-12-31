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
}
