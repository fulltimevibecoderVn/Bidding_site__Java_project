import java.util.*;

class WordCounter {
    private HashMap<String, Integer> wordMap = new HashMap<>();

    // Phân tích văn bản
    public void analyze(String text) {
        // B1: Chuẩn hóa
        text = text.toLowerCase();
        text = text.replaceAll("[^a-zA-Z ]", "");

        // B2: Tách từ
        String[] words = text.split("\\s+");

        // B3: Đếm
        for (String word : words) {
            if (wordMap.containsKey(word)) {
                wordMap.put(word, wordMap.get(word) + 1);
            } else {
                wordMap.put(word, 1);
            }
        }
    }

    // Hiển thị kết quả
    public void displayResult() {
        System.out.println("Word frequency:");

        for (Map.Entry<String, Integer> entry : wordMap.entrySet()) {
            System.out.println(entry.getKey() + " : " + entry.getValue());
        }

        // Tìm từ xuất hiện nhiều nhất
        String maxWord = "";
        int maxCount = 0;

        for (Map.Entry<String, Integer> entry : wordMap.entrySet()) {
            if (entry.getValue() > maxCount) {
                maxCount = entry.getValue();
                maxWord = entry.getKey();
            }
        }

        System.out.println("\nMost frequent word: " + maxWord + " (" + maxCount + " times)");
    }
}
public class Main {
    public static void main(String[] args) {
        String text = "Hello world. This is a java program. Hello java, hello world.";

        WordCounter wc = new WordCounter();
        wc.analyze(text);
        wc.displayResult();
    }
}