package com.tomato.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties
{
    private Cors cors = new Cors();
    private Jwt jwt = new Jwt();
    private Payment payment = new Payment();
    private Eval eval = new Eval();
    private Dispatch dispatch = new Dispatch();
    private MongoDb mongodb = new MongoDb();
    private Groq groq = new Groq();
    private Avatar avatar = new Avatar();

    public Cors getCors()
    {
        return cors;
    }

    public void setCors(Cors cors)
    {
        this.cors = cors;
    }

    public Jwt getJwt()
    {
        return jwt;
    }

    public void setJwt(Jwt jwt)
    {
        this.jwt = jwt;
    }

    public Payment getPayment()
    {
        return payment;
    }

    public void setPayment(Payment payment)
    {
        this.payment = payment;
    }

    public Eval getEval()
    {
        return eval;
    }

    public void setEval(Eval eval)
    {
        this.eval = eval;
    }

    public Dispatch getDispatch()
    {
        return dispatch;
    }

    public void setDispatch(Dispatch dispatch)
    {
        this.dispatch = dispatch;
    }

    public MongoDb getMongodb()
    {
        return mongodb;
    }

    public void setMongodb(MongoDb mongodb)
    {
        this.mongodb = mongodb;
    }

    public Groq getGroq()
    {
        return groq;
    }

    public void setGroq(Groq groq)
    {
        this.groq = groq;
    }

    public Avatar getAvatar()
    {
        return avatar;
    }

    public void setAvatar(Avatar avatar)
    {
        this.avatar = avatar;
    }

    public static class Cors
    {
        private String allowedOrigins = "http://localhost:5173";

        public String getAllowedOrigins()
        {
            return allowedOrigins;
        }

        public void setAllowedOrigins(String allowedOrigins)
        {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public static class Jwt
    {
        private String secret;
        private long expirationMs = 86400000L;

        public String getSecret()
        {
            return secret;
        }

        public void setSecret(String secret)
        {
            this.secret = secret;
        }

        public long getExpirationMs()
        {
            return expirationMs;
        }

        public void setExpirationMs(long expirationMs)
        {
            this.expirationMs = expirationMs;
        }
    }

    public static class Payment
    {
        private String webhookSecret;
        private long toleranceSeconds = 300L;

        public String getWebhookSecret()
        {
            return webhookSecret;
        }

        public void setWebhookSecret(String webhookSecret)
        {
            this.webhookSecret = webhookSecret;
        }

        public long getToleranceSeconds()
        {
            return toleranceSeconds;
        }

        public void setToleranceSeconds(long toleranceSeconds)
        {
            this.toleranceSeconds = toleranceSeconds;
        }
    }

    public static class Eval
    {
        private boolean mode = false;

        public boolean isMode()
        {
            return mode;
        }

        public void setMode(boolean mode)
        {
            this.mode = mode;
        }
    }

    public static class Dispatch
    {
        private double searchRadiusKm = 10.0;
        private long offerTimeoutSeconds = 30L;
        private long riderOfflineSeconds = 60L;
        private double averageSpeedKmh = 25.0;
        private long pollIntervalMs = 2000L;
        private long lockDurationSeconds = 15L;

        public double getSearchRadiusKm()
        {
            return searchRadiusKm;
        }

        public void setSearchRadiusKm(double searchRadiusKm)
        {
            this.searchRadiusKm = searchRadiusKm;
        }

        public long getOfferTimeoutSeconds()
        {
            return offerTimeoutSeconds;
        }

        public void setOfferTimeoutSeconds(long offerTimeoutSeconds)
        {
            this.offerTimeoutSeconds = offerTimeoutSeconds;
        }

        public long getRiderOfflineSeconds()
        {
            return riderOfflineSeconds;
        }

        public void setRiderOfflineSeconds(long riderOfflineSeconds)
        {
            this.riderOfflineSeconds = riderOfflineSeconds;
        }

        public double getAverageSpeedKmh()
        {
            return averageSpeedKmh;
        }

        public void setAverageSpeedKmh(double averageSpeedKmh)
        {
            this.averageSpeedKmh = averageSpeedKmh;
        }

        public long getPollIntervalMs()
        {
            return pollIntervalMs;
        }

        public void setPollIntervalMs(long pollIntervalMs)
        {
            this.pollIntervalMs = pollIntervalMs;
        }

        public long getLockDurationSeconds()
        {
            return lockDurationSeconds;
        }

        public void setLockDurationSeconds(long lockDurationSeconds)
        {
            this.lockDurationSeconds = lockDurationSeconds;
        }
    }

    public static class MongoDb
    {
        private boolean transactionsEnabled = true;

        public boolean isTransactionsEnabled()
        {
            return transactionsEnabled;
        }

        public void setTransactionsEnabled(boolean transactionsEnabled)
        {
            this.transactionsEnabled = transactionsEnabled;
        }
    }

    public static class Groq
    {
        private String apiKey;
        private String model = "llama-3.3-70b-versatile";
        private String apiUrl = "https://api.groq.com/openai/v1/chat/completions";
        private int timeoutMs = 10000;

        public String getApiKey()
        {
            return apiKey;
        }

        public void setApiKey(String apiKey)
        {
            this.apiKey = apiKey;
        }

        public String getModel()
        {
            return model;
        }

        public void setModel(String model)
        {
            this.model = model;
        }

        public String getApiUrl()
        {
            return apiUrl;
        }

        public void setApiUrl(String apiUrl)
        {
            this.apiUrl = apiUrl;
        }

        public int getTimeoutMs()
        {
            return timeoutMs;
        }

        public void setTimeoutMs(int timeoutMs)
        {
            this.timeoutMs = timeoutMs;
        }
    }

    public static class Avatar
    {
        private long maxBytes = 2L * 1024L * 1024L;
        private int maxDimension = 512;
        private float jpegQuality = 0.82f;
        private String gridfsBucket = "avatars";

        public long getMaxBytes()
        {
            return maxBytes;
        }

        public void setMaxBytes(long maxBytes)
        {
            this.maxBytes = maxBytes;
        }

        public int getMaxDimension()
        {
            return maxDimension;
        }

        public void setMaxDimension(int maxDimension)
        {
            this.maxDimension = maxDimension;
        }

        public float getJpegQuality()
        {
            return jpegQuality;
        }

        public void setJpegQuality(float jpegQuality)
        {
            this.jpegQuality = jpegQuality;
        }

        public String getGridfsBucket()
        {
            return gridfsBucket;
        }

        public void setGridfsBucket(String gridfsBucket)
        {
            this.gridfsBucket = gridfsBucket;
        }
    }
}
