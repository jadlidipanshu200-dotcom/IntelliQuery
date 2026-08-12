package com.intelliquery.controller;

import com.intelliquery.model.AnalysisRequest;
import com.intelliquery.model.AnalysisResult;
import com.intelliquery.service.SqlAnalyzerService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@CrossOrigin
public class AnalysisController {

    private final SqlAnalyzerService analyzerService;

    public AnalysisController(SqlAnalyzerService analyzerService) {
        this.analyzerService = analyzerService;
    }

    @PostMapping("/analyze")
    public AnalysisResult analyze(@RequestBody AnalysisRequest request) {
        return analyzerService.analyze(request.query(), request.dialect());
    }

    @GetMapping("/health")
    public String health() {
        return "IntelliQuery API is running";
    }
}
