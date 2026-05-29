package com.fakenews.system.controller.dataset;

import com.fakenews.system.dto.DatasetExampleDetailResponse;
import com.fakenews.system.dto.DatasetExampleListResponse;
import com.fakenews.system.service.ModelGatewayService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system/examples")
public class DatasetExampleController {

    private final ModelGatewayService modelGatewayService;

    public DatasetExampleController(ModelGatewayService modelGatewayService) {
        this.modelGatewayService = modelGatewayService;
    }

    @GetMapping(value = "/test", produces = MediaType.APPLICATION_JSON_VALUE)
    public DatasetExampleListResponse listTestExamples(@RequestParam(name = "language", required = false) String language) {
        return modelGatewayService.listTestExamples(language);
    }

    @GetMapping(value = "/test/{index}", produces = MediaType.APPLICATION_JSON_VALUE)
    public DatasetExampleDetailResponse getTestExample(
            @PathVariable int index,
            @RequestParam(name = "language", required = false) String language
    ) {
        return modelGatewayService.getTestExample(index, language);
    }
}
