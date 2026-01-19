package com.kjy.codinghelper.parser;

import java.util.ArrayList;
import java.util.List;

import com.github.javaparser.StaticJavaParser;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;

public class JavaStructureParser {
	
	/**
     * 자바 소스 코드를 분석하여 의미 단위(클래스 컨텍스트, 메소드 등)로 청크를 나눕니다.
     */
    public List<String> parse(String sourceCode) {
        List<String> chunks = new ArrayList<>();
        try {
            // 1. AST 파싱
            CompilationUnit cu = StaticJavaParser.parse(sourceCode);

            // 2. 클래스/인터페이스 탐색
            cu.findAll(ClassOrInterfaceDeclaration.class).forEach(classDecl -> {
                
                // 전략 A: 클래스 기본 정보 (패키지 + 임포트 + 클래스 선언 + 필드) -> 하나의 청크
                StringBuilder contextChunk = new StringBuilder();
                
                // 패키지 정보
                cu.getPackageDeclaration().ifPresent(pd -> contextChunk.append(pd.toString()).append("\n"));
                
                // 임포트 정보 (중요한 컨텍스트)
                cu.getImports().forEach(imp -> contextChunk.append(imp.toString()));
                contextChunk.append("\n");

                // 클래스 선언부 (Javadoc 포함)
                classDecl.getJavadoc().ifPresent(javadoc -> contextChunk.append(javadoc.toText()).append("\n"));
                contextChunk.append(classDecl.getNameAsString()).append(" Class Context {\n");

                // 필드 정보 (상태값)
                for (FieldDeclaration field : classDecl.getFields()) {
                    contextChunk.append("  ").append(field.toString()).append("\n");
                }
                contextChunk.append("}\n");
                
                chunks.add(contextChunk.toString()); // [청크 1: 클래스 개요]

                // 전략 B: 각 메소드를 개별 청크로 분리 (단, 클래스 소속임을 명시)
                for (MethodDeclaration method : classDecl.getMethods()) {
                    StringBuilder methodChunk = new StringBuilder();
                    
                    // RAG 검색 정확도를 위해 헤더 추가 ("이 메소드는 OO 클래스의 XX 메소드다")
                    methodChunk.append("File: ").append(classDecl.getNameAsString()).append(".java\n");
                    methodChunk.append("Class: ").append(classDecl.getNameAsString()).append("\n");
                    methodChunk.append("Method Signature: ").append(method.getDeclarationAsString()).append("\n");
                    methodChunk.append("--------------------------------------------------\n");
                    
                    // 실제 메소드 코드
                    methodChunk.append(method.toString());
                    
                    chunks.add(methodChunk.toString()); // [청크 N: 개별 메소드]
                }
            });

        } catch (Exception e) {
            // 파싱 실패 시 (문법 오류 등) -> 그냥 통째로 반환하거나, 기존 방식 사용
            System.err.println("JavaParser failed, falling back to raw text: " + e.getMessage());
            chunks.add(sourceCode);
        }
        return chunks;
    }

}
