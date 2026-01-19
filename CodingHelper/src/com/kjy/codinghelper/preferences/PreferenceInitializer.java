package com.kjy.codinghelper.preferences;

import org.eclipse.core.runtime.preferences.AbstractPreferenceInitializer;
import org.eclipse.jface.preference.IPreferenceStore;

import codinghelper.Activator;


/**
 * 플러그인 설정의 기본값을 초기화
 */
public class PreferenceInitializer extends AbstractPreferenceInitializer {
    public void initializeDefaultPreferences() {
        IPreferenceStore store = Activator.getDefault().getPreferenceStore();
        store.setDefault(PreferenceConstants.P_OLLAMA_URL, "http://localhost:11434");
        
        // --- NEW: 새 설정의 기본값 ---
        // 'ollama'로 설정하면 PC의 환경 변수(PATH)에 등록된 ollama를 사용합니다.
        // 윈도우의 경우 'ollama.exe'로 설정할 수도 있습니다.
        store.setDefault(PreferenceConstants.P_OLLAMA_PATH, "ollama"); 
        store.setDefault(PreferenceConstants.P_OLLAMA_MODEL, "deepseek-coder:6.7b-instruct");
        // --- END NEW ---
    }
}