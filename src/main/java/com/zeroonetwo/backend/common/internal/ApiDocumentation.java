// 공통 실패 스키마를 등록하고 각 API의 개별 응답 명세를 보존한다.
package com.zeroonetwo.backend.common.internal;

import com.zeroonetwo.backend.common.CommonErrorCode;
import io.swagger.v3.oas.models.media.BooleanSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Configuration(proxyBeanMethods = false)
class ApiDocumentation {

	@Bean
	OpenApiCustomizer commonResponses() {
		return api -> {
			var error = new ObjectSchema().required(List.of("code", "message"))
					.addProperty("code", new IntegerSchema().description("서비스 오류 코드"))
					.addProperty("message", new StringSchema());
			api.schema("ApiFailure", new ObjectSchema().required(List.of("success", "data", "error"))
					.addProperty("success", new BooleanSchema()._enum(List.of(false)))
					.addProperty("data", new Schema<>().typesItem("null"))
					.addProperty("error", error));

			// springdoc은 Void를 타입 제약이 없는 빈 스키마로 생성한다.
			Schema<?> empty = api.getComponents().getSchemas().get("ApiResponseVoid");
			if (empty != null) {
				empty.addProperty("data", new Schema<>().typesItem("null"));
			}
			if (api.getPaths() == null) {
				return;
			}
			Set<String> successRefs = new HashSet<>();
			api.getComponents().getSchemas().forEach((name, schema) -> {
				if (name.startsWith("ApiResponse") && schema.getProperties() != null
						&& schema.getProperties().keySet().equals(Set.of("success", "data", "error"))) {
					successRefs.add("#/components/schemas/" + name);
				}
			});
			api.getPaths().values().forEach(path -> path.readOperations()
					.forEach(operation -> documentFailures(operation.getResponses(), successRefs)));
		};
	}

	private void documentFailures(ApiResponses responses, Set<String> successRefs) {
		for (var code : List.of(CommonErrorCode.BAD_REQUEST, CommonErrorCode.UNAUTHORIZED,
				CommonErrorCode.FORBIDDEN, CommonErrorCode.INTERNAL_ERROR)) {
			responses.computeIfAbsent(String.valueOf(code.status().value()), key -> {
				var json = failureMediaType().example(com.zeroonetwo.backend.common.ApiResponse.failure(code));
				return new ApiResponse().description(code.message())
						.content(new Content().addMediaType("application/json", json));
			});
		}

		responses.forEach((status, response) -> {
			if (!status.matches("[45]([0-9]{2}|XX)") || response.get$ref() != null) {
				return;
			}
			var content = response.getContent();
			if (content == null || content.isEmpty()) {
				response.setContent(new Content().addMediaType("application/json", failureMediaType()));
				return;
			}
			// 설명만 지정하면 springdoc이 컨트롤러의 성공 반환 타입을 오류 응답에도 추론한다.
			var wildcard = content.get("*/*");
			if (wildcard != null && needsFailureSchema(wildcard, successRefs)) {
				content.remove("*/*");
				content.putIfAbsent("application/json", wildcard);
			}
			var json = content.get("application/json");
			if (json != null && needsFailureSchema(json, successRefs)) {
				json.setSchema(failureSchema());
			}
		});
	}

	private boolean needsFailureSchema(MediaType media, Set<String> successRefs) {
		var schema = media.getSchema();
		return schema == null || successRefs.contains(schema.get$ref());
	}

	private MediaType failureMediaType() {
		return new MediaType().schema(failureSchema());
	}

	private Schema<?> failureSchema() {
		return new Schema<>().$ref("#/components/schemas/ApiFailure");
	}
}
