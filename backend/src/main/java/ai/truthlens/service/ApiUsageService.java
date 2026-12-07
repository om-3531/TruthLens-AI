package ai.truthlens.service;

import ai.truthlens.entity.Analysis;
import ai.truthlens.entity.ApiUsage;
import ai.truthlens.entity.User;
import ai.truthlens.repository.AnalysisRepository;
import ai.truthlens.repository.ApiUsageRepository;
import ai.truthlens.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiUsageService {

    private final ApiUsageRepository apiUsageRepository;
    private final UserRepository userRepository;
    private final AnalysisRepository analysisRepository;

    public ApiUsageService(
            ApiUsageRepository apiUsageRepository,
            UserRepository userRepository,
            AnalysisRepository analysisRepository
    ) {
        this.apiUsageRepository = apiUsageRepository;
        this.userRepository = userRepository;
        this.analysisRepository = analysisRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            Long userId,
            Long analysisId,
            String provider,
            String operation,
            String modelName,
            Integer promptTokens,
            Integer completionTokens,
            long latencyMs,
            boolean success,
            String errorCode
    ) {
        ApiUsage usage = new ApiUsage();
        if (userId != null) {
            User userRef = userRepository.getReferenceById(userId);
            usage.setUser(userRef);
        }
        if (analysisId != null) {
            Analysis analysisRef = analysisRepository.getReferenceById(analysisId);
            usage.setAnalysis(analysisRef);
        }
        usage.setProvider(provider);
        usage.setOperation(operation);
        usage.setModelName(modelName);
        usage.setPromptTokens(promptTokens);
        usage.setCompletionTokens(completionTokens);
        usage.setLatencyMs((int) Math.min(Integer.MAX_VALUE, Math.max(0, latencyMs)));
        usage.setSuccess(success);
        usage.setErrorCode(errorCode);
        apiUsageRepository.save(usage);
    }
}

