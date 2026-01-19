package com.kjy.codinghelper.preferences;

public class PreferenceConstants {
	
	public static final String P_OLLAMA_URL = "ollamaHostUrl";
	public static final String P_CUSTOM_FORMAT_FILE = "customFormatFilePath";
	
	// --- NEW: Ollama 실행 경로 및 모델명 ---
    public static final String P_OLLAMA_PATH = "ollamaExecutablePath";
    public static final String P_OLLAMA_MODEL = "ollamaModelName";
    // --- END NEW ---
    
 // --- NEW: RAG 대상 프로젝트 목록 (구분자로 연결된 문자열로 저장) ---
    public static final String P_RAG_TARGET_PROJECTS = "ragTargetProjects";
    // --- END NEW ---
	
}

