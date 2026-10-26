package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
import com.example.smartmall.rag.application.GuideSlotProposalParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class GuideSlotProposalParserTests {
    final GuideSlotProposalParser parser=new GuideSlotProposalParser(new ObjectMapper());
    void rejected(String output,String message){assertThatThrownBy(()->parser.parse(output,message)).isInstanceOf(IllegalArgumentException.class).hasMessage("Guide slot proposal is invalid.");}
    @Test void acceptsLiteralLabelsAndExactRmbBoundsWithoutProducingCatalogIds(){
        var proposal=parser.parse(VALID,MESSAGE);
        assertThat(proposal.category().value()).isEqualTo("耳机");assertThat(proposal.budget().min()).isEqualByComparingTo("80");
        assertThat(proposal.budget().max()).isEqualByComparingTo("120");assertThat(proposal.specs().getFirst().name()).isEqualTo("颜色");
        assertThat(proposal.excludeBrands().getFirst().value()).isEqualTo("品牌A");
        assertThatThrownBy(()->proposal.specs().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThat(parser.parse(VALID.replace("80到120元","80-120元"),MESSAGE.replace("80到120元","80-120元")).budget().max()).isEqualByComparingTo("120");
    }
    @Test void rejectsUnknownFieldsDuplicatesTrailingDataMarkdownAndIncompleteShape(){
        for(String output:List.of(VALID.replace("\"category\":","\"categoryId\":\"7\",\"category\":"),
                VALID.replace("\"min\":80","\"min\":1,\"min\":80"),VALID+" {}","```json\n"+VALID+"\n```","{}","[]")) rejected(output,MESSAGE);
    }
    @Test void rejectsUnsupportedOrInventedSourceQuotesAndSpecLabels(){
        rejected(VALID.replace("\"value\":\"耳机\"","\"value\":\"手机\""),MESSAGE);
        rejected(VALID,MESSAGE.replace("通勤","旅行"));
        rejected(VALID.replace("\"name\":\"颜色\"","\"name\":\"尺寸\""),MESSAGE);
        rejected(VALID.replace("不要品牌A","历史说过品牌A"),MESSAGE);
    }
    @Test void rejectsInventedNumericBoundsCurrencyConversionCoercionAndNegativeAmounts(){
        rejected(VALID.replace("\"min\":80","\"min\":79"),MESSAGE);
        rejected(VALID.replace("\"min\":80","\"min\":\"80\""),MESSAGE);
        rejected(VALID.replace("\"max\":120","\"max\":120.001"),MESSAGE);
        rejected(VALID.replace("80到120元","80到120美元"),MESSAGE.replace("80到120元","80到120美元"));
        rejected(VALID.replace("\"min\":80","\"min\":12").replace("80到120元","1200元"),MESSAGE.replace("80到120元","1200元"));
        String negative=EMPTY.replace("\"budget\":null","\"budget\":{\"min\":null,\"max\":120,\"quote\":\"预算-120元\"}");
        rejected(negative,"预算-120元");
        rejected(negative.replace("-120元","−120元"),"预算−120元");
    }
    @Test void boundsPayloadCollectionsAndRepeatedLabels(){
        rejected("x".repeat(12001),MESSAGE);
        String duplicate=VALID.replace("{\"name\":\"颜色\",\"value\":\"黑色\",\"quote\":\"颜色黑色\"}",
                "{\"name\":\"颜色\",\"value\":\"黑色\",\"quote\":\"颜色黑色\"},{\"name\":\"颜色\",\"value\":\"黑色\",\"quote\":\"颜色黑色\"}");
        rejected(duplicate,MESSAGE);
        String brand="{\"value\":\"品牌A\",\"quote\":\"不要品牌A\"}";
        rejected(EMPTY.replace("\"excludeBrands\":[]","\"excludeBrands\":["+String.join(",",java.util.Collections.nCopies(11,brand))+"]"),MESSAGE);
        rejected(VALID,"x".repeat(2001));
    }
    @Test void explicitEmptyProposalRemainsEmptyAndCannotInventDefaults(){
        var empty=parser.parse(EMPTY,"你好");assertThat(empty.empty()).isTrue();assertThat(empty.category()).isNull();assertThat(empty.budget()).isNull();
    }
}
