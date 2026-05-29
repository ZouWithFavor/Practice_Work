package com.fakenews.system.support;

import com.fakenews.system.dto.AnalysisCardResponse;
import com.fakenews.system.dto.ExplanationResponse;
import com.fakenews.system.dto.ManualReviewGuidanceResponse;
import com.fakenews.system.dto.NodeAttention;
import com.fakenews.system.dto.PredictionReferenceContext;
import com.fakenews.system.dto.TokenAttention;
import com.fakenews.system.dto.WorkspaceSignalResponse;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class PresentationTextSupport {

    private PresentationTextSupport() {
    }

    public static String labelDisplay(String label) {
        String normalized = normalizeCode(label);
        if ("rumour".equals(normalized)) {
            return "谣言";
        }
        if ("non-rumour".equals(normalized)) {
            return "非谣言";
        }
        return StringUtils.hasText(label) ? label.trim() : null;
    }

    public static Map<String, Double> probabilitiesDisplay(Map<String, Double> probabilities) {
        LinkedHashMap<String, Double> displayMap = new LinkedHashMap<>();
        if (probabilities == null || probabilities.isEmpty()) {
            return displayMap;
        }
        probabilities.forEach((label, value) -> displayMap.put(labelDisplay(label), value));
        return displayMap;
    }

    public static String taskStatusDisplay(String status) {
        String normalized = normalizeCode(status);
        if ("success".equals(normalized)) {
            return "已完成";
        }
        if ("running".equals(normalized)) {
            return "处理中";
        }
        if ("failed".equals(normalized)) {
            return "失败";
        }
        if ("pending".equals(normalized)) {
            return "待处理";
        }
        return StringUtils.hasText(status) ? status.trim() : null;
    }

    public static String reviewStatusDisplay(String status, Boolean needManualReview) {
        String normalized = normalizeCode(status);
        if (normalized == null && Boolean.TRUE.equals(needManualReview)) {
            normalized = "pending";
        }
        if ("pending".equals(normalized)) {
            return "待处理";
        }
        if ("assigned".equals(normalized)) {
            return "已分配";
        }
        if ("in_review".equals(normalized)) {
            return "复核中";
        }
        if ("finished".equals(normalized)) {
            return "已完成";
        }
        if ("rejected".equals(normalized)) {
            return "已驳回";
        }
        return StringUtils.hasText(status) ? status.trim() : null;
    }

    public static String requestModeDisplay(String requestMode) {
        String normalized = normalizeCode(requestMode);
        if ("predict".equals(normalized)) {
            return "检测结果";
        }
        if ("explain".equals(normalized)) {
            return "检测结果 + 解释";
        }
        if ("batch".equals(normalized)) {
            return "批量检测";
        }
        return StringUtils.hasText(requestMode) ? requestMode.trim() : null;
    }

    public static String adminRoleDisplay(String roleCode) {
        String normalized = normalizeCode(roleCode);
        if ("user".equals(normalized)) {
            return "普通用户";
        }
        if ("admin".equals(normalized)) {
            return "管理员";
        }
        if ("super_admin".equals(normalized)) {
            return "超级管理员";
        }
        if ("anonymous".equals(normalized)) {
            return "匿名用户";
        }
        return StringUtils.hasText(roleCode) ? roleCode.trim() : null;
    }

    public static String userStatusDisplay(Integer status) {
        if (status == null) {
            return null;
        }
        return status == 1 ? "启用" : "停用";
    }

    public static String trainingStatusDisplay(String status) {
        String normalized = normalizeCode(status);
        if ("pending".equals(normalized)) {
            return "待开始";
        }
        if ("running".equals(normalized)) {
            return "运行中";
        }
        if ("success".equals(normalized)) {
            return "已完成";
        }
        if ("failed".equals(normalized)) {
            return "失败";
        }
        if ("cancelled".equals(normalized)) {
            return "已取消";
        }
        return StringUtils.hasText(status) ? status.trim() : null;
    }

    public static String modelStatusDisplay(String status) {
        String normalized = normalizeCode(status);
        if ("draft".equals(normalized)) {
            return "草稿";
        }
        if ("training".equals(normalized)) {
            return "训练中";
        }
        if ("available".equals(normalized)) {
            return "可切换";
        }
        if ("online".equals(normalized)) {
            return "在线中";
        }
        if ("archived".equals(normalized)) {
            return "已归档";
        }
        if ("deprecated".equals(normalized)) {
            return "已删除";
        }
        if ("failed".equals(normalized)) {
            return "异常";
        }
        if ("offline".equals(normalized)) {
            return "离线";
        }
        return StringUtils.hasText(status) ? status.trim() : null;
    }

    public static String operationResultDisplay(String status) {
        String normalized = normalizeCode(status);
        if ("success".equals(normalized)) {
            return "成功";
        }
        if ("failed".equals(normalized)) {
            return "失败";
        }
        return StringUtils.hasText(status) ? status.trim() : null;
    }

    public static String resultTone(String label) {
        String normalized = normalizeCode(label);
        if ("rumour".equals(normalized)) {
            return "risk";
        }
        if ("non-rumour".equals(normalized)) {
            return "safe";
        }
        return "neutral";
    }

    public static String resultTitle(String label) {
        String normalized = normalizeCode(label);
        if ("rumour".equals(normalized)) {
            return "该事件存在较高的失真传播风险";
        }
        if ("non-rumour".equals(normalized)) {
            return "该事件更接近可信传播";
        }
        return "检测已完成";
    }

    public static String resultSummary(String label, Double confidence) {
        String confidenceText = confidence == null
                ? "暂未返回"
                : String.format(Locale.ROOT, "%.2f%%", confidence * 100);
        String normalized = normalizeCode(label);
        if ("rumour".equals(normalized)) {
            return "系统当前更倾向于将该事件判定为“谣言”，置信度为 " + confidenceText
                    + "。建议优先核查原始来源、关键扩散账号和事实出处。";
        }
        if ("non-rumour".equals(normalized)) {
            return "系统当前更倾向于将该事件判定为“非谣言”，置信度为 " + confidenceText
                    + "。仍建议结合权威信息源继续交叉确认。";
        }
        return "系统已经完成判断，当前置信度为 " + confidenceText + "。";
    }

    public static List<String> resultAdviceItems(String label) {
        String normalized = normalizeCode(label);
        if ("rumour".equals(normalized)) {
            return List.of(
                    "优先核查原始内容是否来自权威渠道，避免继续扩散未证实的信息。",
                    "重点查看高权重传播节点，识别推动扩散的关键账号和转发链路。",
                    "结合时间线和外部事实来源，对影响较大的关键词逐项核验。"
            );
        }
        if ("non-rumour".equals(normalized)) {
            return List.of(
                    "继续观察后续传播节点，确认讨论中是否出现误导性改写。",
                    "即使结果偏向非谣言，也建议保留权威来源作为最终依据。",
                    "如果事件仍在快速扩散，可补充新节点后重新分析。"
            );
        }
        return List.of(
                "先前往事件录入页填写原始内容和传播节点。",
                "如果想快速体验流程，可以先导入参考样例。",
                "准备完成后，重新发起检测或直接打开深度分析。"
        );
    }

    public static WorkspaceSignalResponse workspaceSignal(
            String label,
            Double confidence,
            ManualReviewGuidanceResponse manualReview
    ) {
        if (manualReview != null && Boolean.TRUE.equals(manualReview.needed())) {
            return new WorkspaceSignalResponse(
                    StringUtils.hasText(manualReview.title()) ? manualReview.title().trim() : "建议人工复核",
                    StringUtils.hasText(manualReview.reason()) ? manualReview.reason().trim() : "当前结果已经触发人工复核提示，建议优先核查来源与关键传播节点。",
                    "risk"
            );
        }

        return new WorkspaceSignalResponse(
                resultTitle(label),
                resultSummary(label, confidence),
                resultTone(label)
        );
    }

    public static WorkspaceSignalResponse reviewedWorkspaceSignal(String finalLabel, String finalComment) {
        String labelDisplay = labelDisplay(finalLabel);
        String baseDetail = "当前历史记录已经完成人工复核，最终判定为“" + labelDisplay + "”。";
        String detail = StringUtils.hasText(finalComment)
                ? baseDetail + " 复核意见：" + finalComment.trim()
                : baseDetail;
        return new WorkspaceSignalResponse(
                "人工复核已完成",
                detail,
                resultTone(finalLabel)
        );
    }

    public static List<AnalysisCardResponse> analysisCards(
            String label,
            Double confidence,
            Boolean needManualReview,
            boolean reviewFinished,
            ExplanationResponse explanation
    ) {
        return List.of(
                new AnalysisCardResponse(
                        "检测结论",
                        firstNonBlank(labelDisplay(label), label, "-"),
                        "深度分析会结合文本和传播结构解释这次判断"
                ),
                new AnalysisCardResponse(
                        "当前置信度",
                        formatPercent(confidence),
                        reviewFinished
                                ? "当前结果已由人工复核确认"
                                : (Boolean.TRUE.equals(needManualReview) ? "当前结果建议人工复核" : "当前结果未触发人工复核")
                ),
                new AnalysisCardResponse(
                        "分析节点数",
                        totalNodeCount(explanation) + " 个",
                        "传播深度达到 " + maxPathLength(explanation) + " 层"
                )
        );
    }

    public static List<String> analysisInsights(ExplanationResponse explanation) {
        TokenAttention focusWord = firstFocusWord(explanation);
        NodeAttention focusNode = firstFocusNode(explanation);

        return List.of(
                "当前事件共纳入 " + totalNodeCount(explanation) + " 个传播节点进行分析，传播深度达到 " + maxPathLength(explanation) + " 层。",
                focusNode == null
                        ? "当前还没有识别出高权重传播节点。"
                        : "模型当前最关注的传播节点是“" + nodeDisplayName(focusNode) + "”，说明这一位置对最终结论影响更大。",
                focusWord == null
                        ? "当前还没有生成关键词影响结果。"
                        : "文本侧最敏感的关键词是“" + focusWord.token() + "”，适合在人工核查时优先关注。"
        );
    }

    public static List<String> analysisChartSummary(ExplanationResponse explanation) {
        int projectionCount = explanation == null || explanation.projectionPoints() == null
                ? 0
                : explanation.projectionPoints().size();
        int edgeCount = explanation == null
                || explanation.propagationGraph() == null
                || explanation.propagationGraph().edges() == null
                ? 0
                : explanation.propagationGraph().edges().size();

        return List.of(
                "投影图展示 " + projectionCount + " 个节点的相对位置",
                "传播图包含 " + edgeCount + " 条可见连接"
        );
    }

    public static List<TokenAttention> analysisFocusWords(ExplanationResponse explanation, int limit) {
        if (explanation == null || limit <= 0) {
            return List.of();
        }

        List<TokenAttention> topWords = explanation.topWords();
        if (topWords != null && !topWords.isEmpty()) {
            return topWords.stream()
                    .limit(limit)
                    .toList();
        }

        List<TokenAttention> sourceAttentionTokens = explanation.sourceAttentionTokens();
        if (sourceAttentionTokens == null || sourceAttentionTokens.isEmpty()) {
            return List.of();
        }

        return sourceAttentionTokens.stream()
                .sorted(
                        Comparator.comparing(
                                        (TokenAttention item) -> item.attention() == null ? Double.NEGATIVE_INFINITY : item.attention()
                                )
                                .reversed()
                                .thenComparing(item -> item.position() == null ? Integer.MAX_VALUE : item.position())
                )
                .limit(limit)
                .toList();
    }

    public static ManualReviewGuidanceResponse buildManualReviewGuidance(
            String predictedLabel,
            Double confidence,
            Boolean needManualReview,
            String manualReviewReason,
            PredictionReferenceContext referenceContext
    ) {
        String normalizedPredictedLabel = normalizeCode(predictedLabel);
        String normalizedReferenceLabel = referenceContext == null ? null : normalizeCode(referenceContext.referenceLabel());
        String referenceLabelDisplay = labelDisplay(referenceContext == null ? null : referenceContext.referenceLabel());
        Integer referenceExampleNumber = referenceContext == null ? null : referenceContext.exampleNumber();

        if (normalizedPredictedLabel != null
                && normalizedReferenceLabel != null
                && !normalizedPredictedLabel.equals(normalizedReferenceLabel)) {
            return new ManualReviewGuidanceResponse(
                    Boolean.TRUE,
                    "建议人工复核",
                    "当前预测结果为“" + labelDisplay(predictedLabel) + "”，但导入的参考样例 "
                            + referenceExampleNumber + " 标注为“" + referenceLabelDisplay + "”。",
                    confidence,
                    referenceContext.referenceLabel(),
                    referenceLabelDisplay,
                    referenceExampleNumber
            );
        }

        if (Boolean.TRUE.equals(needManualReview)) {
            return new ManualReviewGuidanceResponse(
                    Boolean.TRUE,
                    "建议人工复核",
                    StringUtils.hasText(manualReviewReason)
                            ? manualReviewReason.trim()
                            : "当前结果已经触发后端的人工复核规则。",
                    confidence,
                    referenceContext == null ? null : referenceContext.referenceLabel(),
                    referenceLabelDisplay,
                    referenceExampleNumber
            );
        }

        return new ManualReviewGuidanceResponse(
                Boolean.FALSE,
                "",
                "",
                confidence,
                referenceContext == null ? null : referenceContext.referenceLabel(),
                referenceLabelDisplay,
                referenceExampleNumber
        );
    }

    private static TokenAttention firstFocusWord(ExplanationResponse explanation) {
        List<TokenAttention> focusWords = analysisFocusWords(explanation, 10);
        return focusWords.isEmpty() ? null : focusWords.get(0);
    }

    private static NodeAttention firstFocusNode(ExplanationResponse explanation) {
        if (explanation == null || explanation.topNodes() == null || explanation.topNodes().isEmpty()) {
            return null;
        }
        return explanation.topNodes().get(0);
    }

    private static int totalNodeCount(ExplanationResponse explanation) {
        if (explanation == null) {
            return 0;
        }
        if (explanation.propagationGraph() != null && explanation.propagationGraph().nodes() != null) {
            return explanation.propagationGraph().nodes().size();
        }
        return explanation.totalNodes() == null ? 0 : explanation.totalNodes();
    }

    private static int maxPathLength(ExplanationResponse explanation) {
        if (explanation == null || explanation.propagationGraph() == null || explanation.propagationGraph().maxPathLength() == null) {
            return 0;
        }
        return explanation.propagationGraph().maxPathLength();
    }

    private static String formatPercent(Double value) {
        return value == null
                ? "-"
                : String.format(Locale.ROOT, "%.2f%%", value * 100);
    }

    private static String nodeDisplayName(NodeAttention node) {
        if (node == null) {
            return "未知节点";
        }
        if (StringUtils.hasText(node.displayName())) {
            return node.displayName().trim();
        }
        if (StringUtils.hasText(node.screenName())) {
            return node.screenName().trim();
        }
        return node.position() == null ? "未知节点" : "节点 " + node.position();
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    private static String normalizeCode(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
