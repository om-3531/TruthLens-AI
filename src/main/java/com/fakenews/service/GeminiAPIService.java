package com.fakenews.service;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonArray;
import okhttp3.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/**
 * Gemini API Service
 * Handles communication with Google's Gemini API for fake news detection
 */
public class GeminiAPIService {
    private static final String API_KEY;
    private static final String API_URL;
    private static final OkHttpClient client;

    static {
        Properties properties = new Properties();
        try {
            InputStream input = GeminiAPIService.class.getClassLoader()
                    .getResourceAsStream("config.properties");
            if (input != null) {
                properties.load(input);
                API_KEY = properties.getProperty("gemini.api.key");
                API_URL = properties.getProperty("gemini.api.url");
            } else {
                throw new RuntimeException("config.properties not found");
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to load API configuration", e);
        }

        // Configure HTTP client with timeouts
        client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    /**
     * Analyze news text for authenticity using Gemini API
     * @param newsText The news article or text to analyze
     * @return Analysis result containing verdict and explanation
     * @throws IOException if API call fails
     */
    public static AnalysisResult analyzeNews(String newsText) throws IOException {
        if (newsText == null || newsText.trim().isEmpty()) {
            throw new IllegalArgumentException("News text cannot be empty");
        }

        if (API_KEY == null || API_KEY.equals("YOUR_GEMINI_API_KEY_HERE")) {
            throw new IllegalStateException("Gemini API key not configured. Please update config.properties");
        }

        // Create prompt for Gemini
        String prompt = createAnalysisPrompt(newsText);

        // Build request body
        JsonObject requestBody = new JsonObject();
        JsonArray contents = new JsonArray();
        JsonObject content = new JsonObject();
        JsonArray parts = new JsonArray();
        JsonObject part = new JsonObject();
        
        part.addProperty("text", prompt);
        parts.add(part);
        content.add("parts", parts);
        contents.add(content);
        requestBody.add("contents", contents);

        // Add generation config for better results
        JsonObject generationConfig = new JsonObject();
        generationConfig.addProperty("temperature", 0.7);
        generationConfig.addProperty("topK", 40);
        generationConfig.addProperty("topP", 0.95);
        generationConfig.addProperty("maxOutputTokens", 300);
        requestBody.add("generationConfig", generationConfig);

        // Make API call
        RequestBody body = RequestBody.create(
                requestBody.toString(),
                MediaType.parse("application/json; charset=utf-8")
        );

        Request request = new Request.Builder()
                .url(API_URL + "?key=" + API_KEY)
                .post(body)
                .addHeader("Content-Type", "application/json")
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String errorBody = response.body() != null ? response.body().string() : "No error details";
                System.err.println("API Error: " + response.code());
                System.err.println("Request URL: " + API_URL + " (key redacted)");
                throw new IOException("API call failed: " + response.code() + " - " + response.message() + "\nDetails: " + errorBody);
            }

            String responseBody = response.body().string();
            return parseResponse(responseBody);
        }
    }

    /**
     * Create analysis prompt for Gemini
     */
    private static String createAnalysisPrompt(String newsText) {
        return "Analyze this news briefly:\n\"" + newsText + "\"\n\nProvide ONLY:\n1. Verdict: REAL/FAKE/UNCERTAIN\n2. Confidence: X%\n3. One line reason\n\nBe concise.";
    }

    /**
     * Parse Gemini API response - handles plain text responses
     */
    private static AnalysisResult parseResponse(String responseBody) {
        try {
            JsonObject jsonResponse = JsonParser.parseString(responseBody).getAsJsonObject();
            
            // Extract text from response with proper null checks
            String responseText = "";
            
            if (jsonResponse.has("candidates") && jsonResponse.get("candidates").isJsonArray()) {
                JsonArray candidates = jsonResponse.getAsJsonArray("candidates");
                if (candidates.size() > 0) {
                    JsonObject candidate = candidates.get(0).getAsJsonObject();
                    if (candidate.has("content")) {
                        JsonObject content = candidate.getAsJsonObject("content");
                        if (content.has("parts") && content.get("parts").isJsonArray()) {
                            JsonArray parts = content.getAsJsonArray("parts");
                            if (parts.size() > 0) {
                                JsonObject part = parts.get(0).getAsJsonObject();
                                if (part.has("text")) {
                                    responseText = part.get("text").getAsString();
                                }
                            }
                        }
                    }
                }
            }
            
            if (responseText.isEmpty()) {
                throw new Exception("No response text found in API response");
            }

            AnalysisResult result = new AnalysisResult();
            
            // Parse the natural language response
            String lowerResponse = responseText.toLowerCase();
            
            // Determine verdict
            if (lowerResponse.contains("fake news") || lowerResponse.contains("verdict: fake") || 
                lowerResponse.contains("likely fake") || lowerResponse.contains("is fake") ||
                lowerResponse.contains("false information") || lowerResponse.contains("misinformation")) {
                result.setVerdict("FAKE");
            } else if (lowerResponse.contains("real news") || lowerResponse.contains("verdict: real") || 
                       lowerResponse.contains("likely real") || lowerResponse.contains("is real") ||
                       lowerResponse.contains("credible") || lowerResponse.contains("legitimate") ||
                       lowerResponse.contains("accurate")) {
                result.setVerdict("REAL");
            } else {
                result.setVerdict("UNCERTAIN");
            }
            
            // Extract confidence (look for percentage)
            double confidence = 50.0;
            if (lowerResponse.contains("confidence")) {
                String[] parts = lowerResponse.split("confidence");
                if (parts.length > 1) {
                    String confidencePart = parts[1];
                    for (String word : confidencePart.split("\\s+")) {
                        if (word.matches("\\d+%?")) {
                            confidence = Double.parseDouble(word.replace("%", ""));
                            break;
                        }
                    }
                }
            }
            result.setConfidence(confidence);
            
            // Use the full response as reasoning
            result.setReasoning(responseText);
            result.setRedFlags("");
            result.setRecommendation("Verify through multiple trusted sources before sharing.");

            return result;

        } catch (Exception e) {
            e.printStackTrace();
            System.err.println("Full response body: " + responseBody);
            
            // Return default result if parsing fails
            AnalysisResult result = new AnalysisResult();
            result.setVerdict("ERROR");
            result.setConfidence(0);
            result.setReasoning("Unable to get response from Gemini API. Please check your internet connection and API key.");
            result.setRedFlags("");
            result.setRecommendation("Please try again or verify your API configuration.");
            return result;
        }
    }

    /**
     * Analysis Result class
     */
    public static class AnalysisResult {
        private String verdict;
        private double confidence;
        private String reasoning;
        private String redFlags;
        private String recommendation;

        public String getVerdict() {
            return verdict;
        }

        public void setVerdict(String verdict) {
            this.verdict = verdict;
        }

        public double getConfidence() {
            return confidence;
        }

        public void setConfidence(double confidence) {
            this.confidence = confidence;
        }

        public String getReasoning() {
            return reasoning;
        }

        public void setReasoning(String reasoning) {
            this.reasoning = reasoning;
        }

        public String getRedFlags() {
            return redFlags;
        }

        public void setRedFlags(String redFlags) {
            this.redFlags = redFlags;
        }

        public String getRecommendation() {
            return recommendation;
        }

        public void setRecommendation(String recommendation) {
            this.recommendation = recommendation;
        }

        public boolean isReal() {
            return "REAL".equalsIgnoreCase(verdict);
        }

        public boolean isFake() {
            return "FAKE".equalsIgnoreCase(verdict);
        }

        public boolean isUncertain() {
            return "UNCERTAIN".equalsIgnoreCase(verdict);
        }
    }
}
