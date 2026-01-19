package com.kjy.codinghelper.views;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.jface.preference.FieldEditor;
import org.eclipse.jface.preference.FieldEditorPreferencePage;
import org.eclipse.jface.preference.FileFieldEditor;
import org.eclipse.jface.preference.StringFieldEditor;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPreferencePage;

import com.kjy.codinghelper.preferences.PreferenceConstants;
import com.kjy.codinghelper.rag.RagService;

import codinghelper.Activator;

/**
 * Eclipse > Preferences 에 표시될 UI 페이지
 */
public class CodingHelperPreferencePage extends FieldEditorPreferencePage implements IWorkbenchPreferencePage {

//	private Table projectTable;
	
	public CodingHelperPreferencePage() {
		super(GRID);
		setPreferenceStore(Activator.getDefault().getPreferenceStore());
		setDescription("Settings for the Coding Helper Plug-in");
	}

	@Override
	protected void createFieldEditors() {
		// Ollama URL을 입력받을 텍스트 필드
		addField(new StringFieldEditor(PreferenceConstants.P_OLLAMA_URL, "&Ollama Host URL:", getFieldEditorParent()));
		
		// 2. Ollama 경로 (수정됨: OptionalFileFieldEditor 사용)
        // - 비어있어도 에러를 내지 않도록 커스텀 클래스 사용
        OptionalFileFieldEditor pathEditor = new OptionalFileFieldEditor(
                PreferenceConstants.P_OLLAMA_PATH, 
                "&Ollama Executable Path:", 
                getFieldEditorParent());
        pathEditor.setFileExtensions(new String[] {"*.exe", "*.*"});
        addField(pathEditor);
        // --- END NEW ---
        
        // --- NEW: Ollama 모델명 ---
        addField(new StringFieldEditor(
                PreferenceConstants.P_OLLAMA_MODEL,
                "&Default Model Name:",
                getFieldEditorParent()));
        // --- END NEW ---

     // 4. 포맷 파일 (수정됨: OptionalFileFieldEditor 사용)
        OptionalFileFieldEditor formatEditor = new OptionalFileFieldEditor(
                PreferenceConstants.P_CUSTOM_FORMAT_FILE, 
                "&Custom Formatter File:", 
                getFieldEditorParent());
        formatEditor.setFileExtensions(new String[] {"*.properties", "*.txt"});
        addField(formatEditor);
        
        // --- NEW: 커스텀 FieldEditor를 사용하여 프로젝트 선택 UI 추가 ---
        // 이제 이클립스가 이 테이블의 변경 사항을 감지할 수 있습니다.
        addField(new ProjectScopeFieldEditor(
                PreferenceConstants.P_RAG_TARGET_PROJECTS, 
                "RAG Search Scope (Internal Projects)", 
                getFieldEditorParent()));
        // --- END NEW ---
	}
	
	/**
     * Apply 또는 OK 버튼을 눌렀을 때 호출됨
     */
    @Override
    public boolean performOk() {
        // 1. 부모의 performOk()가 각 FieldEditor의 doStore()를 호출하여
        //    설정값을 자동으로 파일에 저장합니다.
        boolean superResult = super.performOk();
        
        // 2. 저장이 성공적으로 끝났으면 인덱싱 Job 실행
        if (superResult) {
            new RagService().runIndexingJob();
        }
        
        return superResult;
    }
	
//	private void createProjectSelectionGroup(Composite parent) {
//        Group group = new Group(parent, SWT.NONE);
//        group.setText("RAG Search Scope (Internal Projects)");
//        GridData gd = new GridData(SWT.FILL, SWT.FILL, true, true, 2, 1);
//        group.setLayoutData(gd);
//        group.setLayout(new GridLayout(1, false));
//
//        projectTable = new Table(group, SWT.CHECK | SWT.BORDER | SWT.V_SCROLL | SWT.H_SCROLL);
//        projectTable.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
//        
//        // 1. 워크스페이스의 모든 프로젝트 가져오기
//        IProject[] projects = ResourcesPlugin.getWorkspace().getRoot().getProjects();
//        
//        // 2. 저장된 설정(체크된 프로젝트 목록) 읽어오기
//        // 예: "ProjectA;ProjectB" 형태의 문자열
//        String savedProjectsStr = getPreferenceStore().getString(PreferenceConstants.P_RAG_TARGET_PROJECTS);
//        List<String> checkedList = Arrays.asList(savedProjectsStr.split(";"));
//
//        for (IProject p : projects) {
//            if (p.isOpen()) {
//                TableItem item = new TableItem(projectTable, SWT.NONE);
//                item.setText(p.getName());
//                
//                // 3. 저장된 목록에 이름이 있다면 체크박스 선택 (상태 복원)
//                if (checkedList.contains(p.getName())) {
//                    item.setChecked(true);
//                }
//            }
//        }
//    }
	
//	private void createProjectSelectionGroup(Composite parent) {
//        Group group = new Group(parent, SWT.NONE);
//        group.setText("RAG Search Scope (Internal Projects)");
//        GridData gd = new GridData(SWT.FILL, SWT.FILL, true, true, 2, 1); // 2열 차지
//        group.setLayoutData(gd);
//        group.setLayout(new GridLayout(1, false));
//
//        // 체크박스 테이블 생성
//        projectTable = new Table(group, SWT.CHECK | SWT.BORDER | SWT.V_SCROLL | SWT.H_SCROLL);
//        projectTable.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
//        
//        // 프로젝트 목록 채우기
//        IProject[] projects = ResourcesPlugin.getWorkspace().getRoot().getProjects();
//        
//        // 저장된 설정 읽어오기
//        String savedProjects = getPreferenceStore().getString(PreferenceConstants.P_RAG_TARGET_PROJECTS);
//        List<String> checkedList = Arrays.asList(savedProjects.split(";"));
//
//        for (IProject p : projects) {
//            if (p.isOpen()) {
//                TableItem item = new TableItem(projectTable, SWT.NONE);
//                item.setText(p.getName());
//                // 이전에 저장된 프로젝트라면 체크
//                if (checkedList.contains(p.getName())) {
//                    item.setChecked(true);
//                }
//            }
//        }
//    }
	
	@Override
	public void init(IWorkbench workbench) {}
	
	// ========================================================================
    //  Internal Class 1: 빈 값도 허용하는 파일 선택 에디터 (NEW)
    // ========================================================================
    class OptionalFileFieldEditor extends FileFieldEditor {
        
    	public OptionalFileFieldEditor(String name, String labelText, Composite parent) {
            super(name, labelText, true, FileFieldEditor.VALIDATE_ON_KEY_STROKE, parent);
        }

        @Override
        protected boolean checkState() {

        	String value = getStringValue();
        	
        	// 1. 값이 비어있으면 -> 유효함 (Pass)
            if (value == null || value.trim().isEmpty()) {
                clearErrorMessage();
                return true;
            }
            
            // 2. 값이 경로가 아니라 단순 명령어(예: "ollama")인 경우 -> 유효함 (Pass)
            // (경로 구분자 \ 또는 / 가 없으면 시스템 명령어로 간주)
            boolean isPath = value.contains(System.getProperty("file.separator")) 
                          || value.contains("/") 
                          || value.contains("\\");
            
            if (!isPath) {
                clearErrorMessage();
                return true;
            }

            // 3. 실제 경로(C:\...)인 경우 -> 파일이 존재하는지 엄격하게 검사 (부모 로직)
            return super.checkState();
        }
    }
	
	// ========================================================================
    //  Internal Class: 프로젝트 선택용 커스텀 FieldEditor
    // ========================================================================
    class ProjectScopeFieldEditor extends FieldEditor {

        private Table projectTable;
        private Composite parent;

     // --- (핵심 수정) 초기 상태를 기억할 변수 ---
        private String initialValue = "";
        
        public ProjectScopeFieldEditor(String name, String labelText, Composite parent) {
            init(name, labelText);
            this.parent = parent;
            createControl(parent);
        }

        @Override
        protected void adjustForNumColumns(int numColumns) {
            if (projectTable != null) {
                GridData gd = (GridData) projectTable.getParent().getLayoutData();
                gd.horizontalSpan = numColumns;
            }
        }

        @Override
        protected void doFillIntoGrid(Composite parent, int numColumns) {
            this.parent = parent;
            
            // 그룹 생성
            Group group = new Group(parent, SWT.NONE);
            group.setText(getLabelText());
            GridData gd = new GridData(SWT.FILL, SWT.FILL, true, true, numColumns, 1);
            group.setLayoutData(gd);
            group.setLayout(new GridLayout(1, false));

            // 테이블 생성
            projectTable = new Table(group, SWT.CHECK | SWT.BORDER | SWT.V_SCROLL | SWT.H_SCROLL);
            GridData tableGd = new GridData(SWT.FILL, SWT.FILL, true, true);
            tableGd.heightHint = 150; // 테이블 높이 지정
            projectTable.setLayoutData(tableGd);

            // 프로젝트 목록 채우기
            IProject[] projects = ResourcesPlugin.getWorkspace().getRoot().getProjects();
            for (IProject p : projects) {
                if (p.isOpen()) {
                    TableItem item = new TableItem(projectTable, SWT.NONE);
                    item.setText(p.getName());
                }
            }

         // --- (핵심 수정) 이벤트 리스너 ---
            projectTable.addListener(SWT.Selection, event -> {
                if (event.detail == SWT.CHECK) {
                    // 1. 현재 UI 상태를 문자열로 계산
                    String currentValue = getCurrentValueFromTable();
                    
                 // [DEBUG] 로그 출력
                    System.out.println("[DEBUG] Checkbox Clicked!");
                    System.out.println("   - Initial (Saved): [" + initialValue + "]");
                    System.out.println("   - Current (UI)   : [" + currentValue + "]");
                    System.out.println("   - Is Different?  : " + !initialValue.equals(currentValue));
                    
                    // 2. 로드 당시의 값(initialValue)과 비교하여 이벤트 발생
                    // (두 값이 다르면 Apply 버튼 활성화, 같으면 비활성화)
                    fireValueChanged(VALUE, initialValue, currentValue);
                }
            });
        }

        @Override
        protected void doLoad() {
            if (projectTable != null) {
                String s = getPreferenceStore().getString(getPreferenceName());
                // --- (핵심 수정) 로드된 값을 초기값으로 기억 ---
                this.initialValue = s; 
                System.out.println("[DEBUG] doLoad() called. Initial value set to: [" + s + "]"); // [DEBUG]
                updateTableChecks(s);
            }
        }

        @Override
        protected void doLoadDefault() {
            if (projectTable != null) {
                String s = getPreferenceStore().getDefaultString(getPreferenceName());
                // (주의) 기본값 로드 시에는 초기값을 업데이트하지 않음 (그래야 Apply가 켜짐)
                updateTableChecks(s);
                // 강제로 변경 이벤트 발생 (현재 값 vs 기본값)
                fireValueChanged(VALUE, initialValue, s);
            }
        }

        private void updateTableChecks(String projectListStr) {
            List<String> checkedList = Arrays.asList(projectListStr.split(";"));
            for (TableItem item : projectTable.getItems()) {
                item.setChecked(checkedList.contains(item.getText()));
            }
        }
        
        // --- (추가) 현재 테이블의 체크된 항목을 "ProjA;ProjB" 형태의 문자열로 반환 ---
        private String getCurrentValueFromTable() {
            List<String> checkedProjects = new ArrayList<>();
            for (TableItem item : projectTable.getItems()) {
                if (item.getChecked()) {
                    checkedProjects.add(item.getText());
                }
            }
            return String.join(";", checkedProjects);
        }

        @Override
        protected void doStore() {
            String newValue = getCurrentValueFromTable();
            
            System.out.println("[DEBUG] doStore() called. Saving: [" + newValue + "]"); // [DEBUG]
            
            getPreferenceStore().setValue(getPreferenceName(), newValue);
            
            // --- (핵심 수정) 저장 후에는 현재 값을 '초기값'으로 갱신 ---
            // (그래야 Apply 버튼이 다시 비활성화됨)
            this.initialValue = newValue;
        }

        @Override
        public int getNumberOfControls() {
            return 1;
        }
    }
}