package com.kjy.codinghelper.views;


import java.io.BufferedReader; // --- NEW ---
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException; // --- NEW ---
import java.io.InputStream;
import java.io.InputStreamReader; // --- NEW ---
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.Document;
import org.apache.lucene.document.KnnVectorField;
import org.apache.lucene.document.StoredField;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.KnnVectorQuery;
import org.apache.lucene.search.TopDocs;
import org.apache.lucene.store.Directory;
import org.apache.lucene.store.FSDirectory;
import org.eclipse.core.resources.IContainer;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IResourceVisitor;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Path;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.core.ToolFactory;
import org.eclipse.jdt.core.formatter.CodeFormatter; // --- NEW ---
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.preference.IPreferenceStore;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.window.Window;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.SelectionAdapter;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.text.edits.TextEdit;
import org.eclipse.ui.dialogs.ContainerSelectionDialog;
import org.eclipse.ui.dialogs.FilteredResourcesSelectionDialog;
import org.eclipse.ui.part.ViewPart;

import com.kjy.codinghelper.preferences.PreferenceConstants;
import com.kjy.codinghelper.rag.RagService;

import codinghelper.Activator;


/**
 * This sample class demonstrates how to plug-in a new
 * workbench view. The view shows data obtained from the
 * model. The sample creates a dummy model on the fly,
 * but a real implementation would connect to the model
 * available either in this or another plug-in (e.g. the workspace).
 * The view is connected to the model using a content provider.
 * <p>
 * The view uses a label provider to define how model
 * objects should be presented in the view. Each
 * view can present the same model objects using
 * different labels and icons, if needed. Alternatively,
 * a single label provider can be shared between views
 * in order to ensure that objects of the same type are
 * presented in the same way everywhere.
 * <p>
 */

public class CodingHelperView extends ViewPart {

	/**
	 * The ID of the view as specified by the extension.
	 */
	public static final String ID = "com.kjy.codinghelper.views.CodingHelperView";
	
		// --- UI 위젯 멤버 변수 ---
		private Text originalCodeText;
	    private Text instructionText;
	    private Text generatedCodeText;
	    private Button generateButton;
	    
	    private Label statusCircleLabel;
	    private Label statusTextLabel;
	    private Button refreshButton;
	    private Button toggleOllamaButton;
	    
	    private Label statusLabel;
	    private Combo formatterCombo;
	    
	    private Label fileStatusLabel;
	    private Button applyChangesCheckbox;
	    private Button createNewFileCheckbox;
	    private Text newFileNameText;
	    private Button browsePathButton;
	    
	    private Button ragCheckbox;
	    private Button updateIndexButton;
	    
	    private RagService ragService;
	    
	 // --- NEW: 작업 모드 선택 콤보 ---
	    private Combo modeCombo;
	    private static final String MODE_REFACTOR = "소스코드 생성";
	    private static final String MODE_ANALYZE = "코드 분석 / 설명";
	    
	    // --- 상태 관리 변수 ---
	    // Ollama 연동을 위한 HTTP 클라이언트 (Java 11+)
	    private HttpClient httpClient;
	    private Process ollamaProcess; // 실행 중인 Ollama 프로세스를 저장
	    private IFile currentlyLoadedFile = null; // --- NEW: 현재 로드된 프로젝트 파일을 기억
	    private IContainer saveContainer = null; // --- NEW: 파일 저장 경로를 기억
	    
	    private static final String FORMAT_NONE = "1. 미적용";
	    private static final String FORMAT_ECLIPSE = "2. Eclipse 포맷터";
	    private static final String FORMAT_CUSTOM_ALIGN = "3. 개인 (줄 맞춤)";
	    
	    private static final String EMBEDDING_MODEL = "nomic-embed-text"; // Ollama 임베딩 모델
	    
	    @Override
	    public void createPartControl(Composite parent) {
	    	
	    	this.ragService = new RagService();
	    	
	        // UI 컴포넌트 생성
	        setupUI(parent);
	        
	        // HTTP 클라이언트 초기화
	        this.httpClient = java.net.http.HttpClient.newBuilder()
	                .version(java.net.http.HttpClient.Version.HTTP_1_1)
	                .connectTimeout(java.time.Duration.ofSeconds(10))
	                .build();
	        
	        // --- NEW: 뷰가 처음 열릴 때 Ollama 상태를 확인 ---
	        checkOllamaStatus();
	        // --- END NEW ---
	        
	        // --- (추가) 뷰가 처음 열릴 때 UI 상태 초기화 ---
	        clearAndResetView();
	        
	    }
	    
	    // --- 뷰가 닫힐 때 Ollama 프로세스 강제 종료 ---
	    @Override
	    public void dispose() {
	        if (ollamaProcess != null && ollamaProcess.isAlive()) {
	            ollamaProcess.destroy();
	        }
	        super.dispose();
	    }

	    /**
	     * UI 컴포넌트를 생성하고 배치합니다.
	     * (수직 2열 레이아웃으로 변경하여 안정성 및 높이 맞춤 보장)
	     */
	    private void setupUI(Composite parent) {
	        parent.setLayout(new GridLayout(1, false)); // 부모는 1열

	        // 1. Ollama 상태 표시 패널 (변경 없음)
	        Composite statusComposite = new Composite(parent, SWT.NONE);
	        statusComposite.setLayout(new GridLayout(4, false));
	        statusComposite.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
	        
	        statusCircleLabel = new Label(statusComposite, SWT.NONE);
	        statusCircleLabel.setText("●");
	        statusTextLabel = new Label(statusComposite, SWT.NONE);
	        statusTextLabel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
	        refreshButton = new Button(statusComposite, SWT.PUSH);
	        refreshButton.setText("모델 상태 확인");
	        toggleOllamaButton = new Button(statusComposite, SWT.PUSH);
	        toggleOllamaButton.setText("모델 시작");
	        
	        // --- 2. RAG 설정 패널 (체크박스, 콤보, 인덱싱 버튼) ---
	        Composite ragComposite = new Composite(parent, SWT.NONE);
	        ragComposite.setLayout(new GridLayout(2, false)); 
	        ragComposite.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
	        ragCheckbox = new Button(ragComposite, SWT.CHECK);
	        ragCheckbox.setText("Use Internal Project Search (Configure in Preferences)");
	        
	        // --- NEW: 인덱싱 업데이트 버튼 ---
	        // (Preference 페이지에 가지 않고도 바로 인덱싱 수행)
	        updateIndexButton = new Button(ragComposite, SWT.PUSH);
	        updateIndexButton.setText("🔄 Update Index");
	        updateIndexButton.setToolTipText("Re-index the projects selected in Preferences.");

	        // --- END RAG ---
	        
	        // 3. 작업 모드 + 포맷터 선택 패널
	        Composite optionsComposite = new Composite(parent, SWT.NONE);
	        optionsComposite.setLayout(new GridLayout(4, false)); // 2x2 그리드 (라벨, 콤보, 라벨, 콤보)
	        optionsComposite.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
	        new Label(optionsComposite, SWT.NONE).setText("작업 모드 :");
	        modeCombo = new Combo(optionsComposite, SWT.DROP_DOWN | SWT.READ_ONLY);
	        modeCombo.setItems(new String[] { MODE_REFACTOR, MODE_ANALYZE });
	        modeCombo.select(0); // 기본값: 리팩토링
	        GridData modeComboGridData = new GridData(SWT.FILL, SWT.CENTER, false, false);
	        modeComboGridData.widthHint = 400;
	        modeCombo.setLayoutData(modeComboGridData);

	        // 2. 포맷터 선택 콤보박스 (변경 없음)
	        new Label(optionsComposite, SWT.NONE).setText("코드 스타일 : ");
	        formatterCombo = new Combo(optionsComposite, SWT.DROP_DOWN | SWT.READ_ONLY);
	        formatterCombo.setItems(new String[] { FORMAT_NONE, FORMAT_ECLIPSE, FORMAT_CUSTOM_ALIGN });
	        formatterCombo.select(0);
	        GridData comboGridData = new GridData(SWT.LEFT, SWT.CENTER, false, false);
	        comboGridData.widthHint = 200; 
	        formatterCombo.setLayoutData(comboGridData);
	        
	     // --- (수정) 3. 메인 에디터 패널 (2x3 그리드) ---
	        Composite editorComposite = new Composite(parent, SWT.NONE);
	        editorComposite.setLayout(new GridLayout(2, true)); // 2개의 동일한 너비의 열
	        // editorComposite가 부모의 남은 공간을 모두 차지하도록 설정
	        editorComposite.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 1, 1));

	        // --- (수정) 1행 1열: 왼쪽 버튼 헤더 ---
	        Composite buttonHeader = new Composite(editorComposite, SWT.NONE);
	        buttonHeader.setLayout(new GridLayout(4, false));
	        // (중요) GridData: 가로로 채우고, 세로로는 TOP에 고정
	        buttonHeader.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
	        
	        new Label(buttonHeader, SWT.NONE).setText("1. 대상 코드 : ");
	        Button browseExternalButton = new Button(buttonHeader, SWT.PUSH);
	        browseExternalButton.setText("파일 업로드");
	        Button browseProjectButton = new Button(buttonHeader, SWT.PUSH);
	        browseProjectButton.setText("프로젝트 내 파일 열기");
	        Button clearButton = new Button(buttonHeader, SWT.PUSH);
	        clearButton.setText("초기화");
	        
	        // --- (수정) 1행 2열: 오른쪽 라벨 헤더 ---
	        // (중요) Label 2를 Composite으로 감싸서 buttonHeader와 높이 정렬
	        Composite rightLabelHeader = new Composite(editorComposite, SWT.NONE);
	        rightLabelHeader.setLayout(new GridLayout(1, false));
	        rightLabelHeader.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
	        new Label(rightLabelHeader, SWT.NONE).setText("2. 명령어 입력 : ");
	        
	        // --- (수정) 2행 1열: 파일 상태 라벨 ---
	        fileStatusLabel = new Label(editorComposite, SWT.NONE);
	        fileStatusLabel.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));

	        // --- (수정) 2행 2열: 높이 맞춤용 스페이서 ---
	        Label rightSpacer = new Label(editorComposite, SWT.NONE);
	        rightSpacer.setText(""); // 빈 텍스트
	        rightSpacer.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
	        
	        // --- (수정) 3행 1열: 왼쪽 텍스트 박스 ---
	        originalCodeText = new Text(editorComposite, SWT.BORDER | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL);
	        // (중요) GridData: 남은 공간을 모두 차지
	        originalCodeText.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true)); 
	        originalCodeText.setText("SearchInput t;\n\nTestClass a = new TestClass();\na.setName(t.getName());\na.setAge(t.getAge());");

	        // --- (수정) 3행 2열: 오른쪽 텍스트 박스 ---
	        instructionText = new Text(editorComposite, SWT.BORDER | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL);
	        // (중요) GridData: 남은 공간을 모두 차지
	        instructionText.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
	        instructionText.setText("위의 TestClass 대신 RealClaz로 대체하고\nRealClaz는 get/set으로 다음과 같은 필드를 가져\ncolor,shape,height,width\n\nSearchInput 대신 RealSearchInput으로 대체해줘");
	        // --- (수정 완료) ---


	        // 4. 생성 버튼 (변경 없음)
	        generateButton = new Button(parent, SWT.PUSH);
	        generateButton.setText("소스코드 생성");
	        generateButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 1, 1));
	        
	        // 5. 상태 알림 라벨 (생성 중...) (변경 없음)
	        statusLabel = new Label(parent, SWT.NONE);
	        statusLabel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 1, 1));
	        
	        // 6. 파일 생성 옵션 UI (변경 없음)
	        Composite fileOutputComposite = new Composite(parent, SWT.NONE);
	        fileOutputComposite.setLayout(new GridLayout(4, false)); 
	        fileOutputComposite.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

	        createNewFileCheckbox = new Button(fileOutputComposite, SWT.CHECK);
	        createNewFileCheckbox.setText("파일 생성 여부 : ");

	        new Label(fileOutputComposite, SWT.NONE).setText("파일명 : ");
	        
	        newFileNameText = new Text(fileOutputComposite, SWT.BORDER);
	        GridData fileNameGd = new GridData(SWT.LEFT, SWT.CENTER, false, false);
	        fileNameGd.widthHint = 200; 
	        newFileNameText.setLayoutData(fileNameGd);

	        browsePathButton = new Button(fileOutputComposite, SWT.PUSH);
	        browsePathButton.setText("파일 생성 경로 설정");
	        
	        applyChangesCheckbox = new Button(fileOutputComposite, SWT.CHECK);
	        applyChangesCheckbox.setText("변경 사항 클래스 내 즉시 반영 여부");
	        applyChangesCheckbox.setLayoutData(new GridData(SWT.LEFT, SWT.CENTER, false, false, 4, 1));
	        
	        // 7. 결과 코드 출력창 (변경 없음)
	        new Label(parent, SWT.NONE).setText("3. 소스 코드 생성 결과 : ");
	        generatedCodeText = new Text(parent, SWT.BORDER | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL | SWT.READ_ONLY);
	        generatedCodeText.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 1, 1));
	        generatedCodeText.setEditable(false);

	        // --- 모든 이벤트 리스너 바인딩 (변경 없음) ---
	        bindListeners(parent.getShell(), browseExternalButton, browseProjectButton, clearButton,
	                      createNewFileCheckbox, browsePathButton);
	    }
	    
	    
	   
	    
	    
	    /**
	     * 모든 UI 위젯의 이벤트 리스너를 설정합니다.
	     */
	    private void bindListeners(Shell shell, Button browseExternalButton, Button browseProjectButton,
	                               Button clearButton, Button createNewFileCheckbox, Button browsePathButton) {
	        
	        // Ollama 상태 버튼
	        refreshButton.addSelectionListener(new SelectionAdapter() {
	            @Override public void widgetSelected(SelectionEvent e) { checkOllamaStatus(); }
	        });
	        toggleOllamaButton.addSelectionListener(new SelectionAdapter() {
	            @Override public void widgetSelected(SelectionEvent e) { onToggleOllamaClicked(); }
	        });
	        
	        // 파일 로드 버튼
	        browseExternalButton.addSelectionListener(new SelectionAdapter() {
	            @Override public void widgetSelected(SelectionEvent e) { onBrowseExternalFileClicked(shell); }
	        });
	        browseProjectButton.addSelectionListener(new SelectionAdapter() {
	            @Override public void widgetSelected(SelectionEvent e) { onBrowseProjectFileClicked(shell); }
	        });
	        
	        // Clear 버튼
	        clearButton.addSelectionListener(new SelectionAdapter() {
	            @Override public void widgetSelected(SelectionEvent e) { clearAndResetView(); }
	        });

	        // 파일 생성 체크박스 (연동)
	        createNewFileCheckbox.addSelectionListener(new SelectionAdapter() {
	            @Override
	            public void widgetSelected(SelectionEvent e) {
	                boolean isSelected = createNewFileCheckbox.getSelection();
	                newFileNameText.setEnabled(isSelected);
	                browsePathButton.setEnabled(isSelected);
	            }
	        });
	        
	        // 경로 탐색 버튼
	        browsePathButton.addSelectionListener(new SelectionAdapter() {
	            @Override public void widgetSelected(SelectionEvent e) { onBrowsePathClicked(); }
	        });

	        // 메인 생성 버튼
	        generateButton.addSelectionListener(new SelectionAdapter() {
	            @Override
	            public void widgetSelected(SelectionEvent e) {
	                // 백그라운드 Job에 UI 스레드의 현재 값을 전달
	                runRefactorJob(
	                    createNewFileCheckbox.getSelection(),
	                    newFileNameText.getText(),
	                    applyChangesCheckbox.getSelection(),
	                    ragCheckbox.getSelection() // RAG 사용 여부 전달
	                );
	            }
	        });
	        
	        // --- NEW: 인덱싱 버튼 리스너 ---
	        updateIndexButton.addSelectionListener(new SelectionAdapter() {
	            @Override
	            public void widgetSelected(SelectionEvent e) {
	                // 1. RagService 생성 (또는 필드에 있는 것 사용)
	                if (ragService == null) ragService = new RagService();
	                
	                // 2. 환경설정에 저장된 프로젝트 목록을 기반으로 인덱싱 시작
	                // (별도의 파라미터 없이 호출하면 RagService가 알아서 PreferenceStore를 읽습니다)
	                ragService.runIndexingJob();
	                
	                // (선택 사항) 사용자에게 시작되었다고 알림
	                // showInfoDialog("Indexing Started", "Background indexing job has started based on your Preferences.");
	            }
	        });
	    }
	    
	    /**
	     * (추가) 모든 입력창과 상태를 초기화합니다.
	     */
	    private void clearAndResetView() {
	    	
	        if (originalCodeText == null || originalCodeText.isDisposed()) {
	            return; // UI가 아직 준비되지 않음
	        }
	        
	        // Input 1: 활성화 및 초기화
	        originalCodeText.setText("");
	        originalCodeText.setEditable(true);
	        
	        // Input 2: 초기화
	        instructionText.setText("");
	        
	        // 파일 상태: 초기화
	        currentlyLoadedFile = null;
	        fileStatusLabel.setText("로드된 파일 없음");
	        
	        // --- (수정) 라벨 색상을 기본값(null)으로 리셋 ---
	        fileStatusLabel.setForeground(null);
	        // --- (수정 완료) ---
	        
	        // "Apply Changes" 체크박스: 비활성화 및 체크 해제
	        applyChangesCheckbox.setSelection(false);
	        applyChangesCheckbox.setEnabled(false);
	        
	        // "Create New File" 체크박스: 체크 해제
	        createNewFileCheckbox.setSelection(false);
	        
	        // 파일명/경로: 비활성화 및 초기화
	        newFileNameText.setText("");
	        newFileNameText.setEnabled(false);
	        browsePathButton.setEnabled(false);
	        saveContainer = null;
	        
	        // 결과창 초기화
	        generatedCodeText.setText("");
	        
	        // 포커스를 Input 1로 이동
	        originalCodeText.setFocus();
	    }

	    /**
	     * 리팩토링 작업을 백그라운드 스레드에서 실행
	     * @param createNewFile (UI 스레드에서 읽은) 새 파일 생성 여부
	     * @param newFileName (UI 스레드에서 읽은) 새 파일 이름
	     * @param applyDirectly (UI 스레드에서 읽은) 변경 사항 반영 여부
	     */
	    private void runRefactorJob(boolean createNewFile, String newFileName, boolean applyDirectly, boolean useRag) {
	    	
	        String originalCode = originalCodeText.getText();
	        String instruction = instructionText.getText();
	        String targetModel = getStringPreference(PreferenceConstants.P_OLLAMA_MODEL);
	        
	        String selectedMode = modeCombo.getText();
	        String selectedFormatter = formatterCombo.getText();
	        
	        String formatFilePath = getStringPreference(PreferenceConstants.P_CUSTOM_FORMAT_FILE);

	        setUiLoading(true);

	        // Eclipse Job API를 사용하여 백그라운드 스레드에서 네트워크 작업 수행
	        // (UI 스레드에서 직접 네트워크 호출 시 UI가 멈춤)
	        Job job = new Job("Source Genaration Process...") {
	        	
	            @Override
	            protected IStatus run(IProgressMonitor monitor) {
	            	
	                try {
	                    // 1. 설정에서 Ollama URL 가져오기
	                    String ollamaUrl = getOllamaUrlFromPreferences();
	                    
	                    // 2. (네트워크) Ollama가 켜져있는지 + 모델이 있는지 확인
	                    monitor.setTaskName("Checking Ollama model...");
	                    
	                    boolean available = isModelAvailable(ollamaUrl, targetModel);

	                    if (!available) {
	                        // 모델이 없거나 Ollama가 꺼져있음 (에러는 isModelAvailable 내부에서 처리)
	                        return Status.CANCEL_STATUS;
	                    }
	                    
	                 // --- NEW: RAG 체크박스 확인 ---
	                    boolean useRag = ragCheckbox.getSelection();
	                    
	                    List<String> contextChunks = null;

	                    if (useRag) {
	                        monitor.setTaskName("Searching project index...");
	                        // RagService를 통해 검색
	                        contextChunks = ragService.searchIndex(instruction, 5);
	                    }
	                    // --- END NEW ---

	                    // 3. (네트워크) Ollama API 호출하여 코드 생성
	                    monitor.setTaskName("소스코드 생성 중...");
	                    
	                    String prompt = buildPrompt(originalCode, instruction, selectedMode, contextChunks);
	                    
	                    // AI에게 원본(Raw) 코드 생성 요청
	                    String rawResponse = callOllamaGenerateApi(ollamaUrl, targetModel, prompt);
	                    
	                    // --- NEW: 선택된 포맷터에 따라 후처리 ---
	                    monitor.setTaskName("Processing result...");
	                    String finalResult;
	                    
	                    if (MODE_REFACTOR.equals(selectedMode)) {
	                        switch (selectedFormatter) {
	                        
	                        	case FORMAT_ECLIPSE:
	                        		finalResult = formatEclipse(rawResponse);
	                        		break;
	                            case FORMAT_CUSTOM_ALIGN:
	                                finalResult = formatCustomAlign(rawResponse, formatFilePath);
	                                break;
	                            case FORMAT_NONE:
	                            default:
	                                finalResult = rawResponse;
	                                break;
	                        }
	                    } else { // 분석/설명 모드일 경우 원본 응답 사용
	                        finalResult = rawResponse;
	                    }
	                    
	                    if (MODE_REFACTOR.equals(selectedMode)) {
	                    	// 1. (최우선) 변경 사항 직접 반영
		                    if (applyDirectly && currentlyLoadedFile != null && currentlyLoadedFile.exists()) {
		                    	
		                        monitor.setTaskName("변경 사항 적용 중 : " + currentlyLoadedFile.getName());
		                        
		                        currentlyLoadedFile.setContents(
		                            new java.io.ByteArrayInputStream(finalResult.getBytes(java.nio.charset.StandardCharsets.UTF_8)), 
		                            IFile.FORCE, monitor
		                        );
		                        
		                        updateUi(() -> generatedCodeText.setText("변경 사항 적용 경로: " + currentlyLoadedFile.getFullPath().toString()));
		                    
		                    // 2. (차순위) 새 파일 생성
		                    } else if (createNewFile && newFileName != null && !newFileName.isEmpty()) {
		                    	
		                        if (saveContainer == null) {
		                            updateUi(() -> showErrorDialog("Path Not Set", "Please select a save location using the 'Browse Path...' button."));
		                            return Status.CANCEL_STATUS;
		                        }
		                        
		                        monitor.setTaskName("신규 파일 생성...");
		                        
		                        IFile newFile = saveContainer.getFile(new Path(newFileName));
		                        
		                        // (InputStream으로 변환)
		                        InputStream source = new ByteArrayInputStream(finalResult.getBytes(StandardCharsets.UTF_8));
		                        
		                        if (newFile.exists()) {
		                            // (덮어쓰기)
		                            newFile.setContents(source, true, true, monitor);
		                        } else {
		                            // (새로 생성)
		                            newFile.create(source, true, monitor);
		                        }
		                        updateUi(() -> generatedCodeText.setText("신규 파일이 생성되었습니다 : " + newFile.getFullPath().toString()));
		                    
		                    // 3. (기본) 텍스트 박스에만 표시
		                    } else {
		                         updateUi(() -> generatedCodeText.setText(finalResult));
		                    }
	                    }
	                    else { // 분석/설명 모드일 경우 결과창에만 표시
	                        updateUi(() -> generatedCodeText.setText(finalResult));
	                    }
	                    
	                    return Status.OK_STATUS;

	                } catch (Exception e) {
	                    // 5. 예외 발생 시 (UI 업데이트) 에러 메시지 표시
	                    String errorMsg = "Error: " + e.getMessage();
	                    updateUi(() -> showErrorDialog("Task Error", errorMsg));
	                    return Status.OK_STATUS; // Job은 정상 종료, 에러는 UI로 알림
	                } finally {
	                    // 6. (UI 업데이트) 버튼 활성화
	                    updateUi(() -> setUiLoading(false));
	                }
	            }
	        };

	        job.setUser(true); // 사용자에게 진행 상태가 보이도록 함
	        job.schedule(); // 작업 시작
	    }
	    // --- NEW: Ollama 실행 상태 확인을 위한 메소드들 ---
	    
	    private void onBrowsePathClicked() {
	    	
	        ContainerSelectionDialog dialog = new ContainerSelectionDialog(
	            getSite().getShell(), 
	            ResourcesPlugin.getWorkspace().getRoot(),
	            true, "Select save location (project or folder)"
	        );
	        
	        if (dialog.open() == Window.OK) {
	            Object[] result = dialog.getResult();
	            if (result.length == 1) {
	                IPath path = new Path(result[0].toString());
	                saveContainer = (IContainer) ResourcesPlugin.getWorkspace().getRoot().findMember(path);
	                // (선택 사항) saveContainer.getFullPath().toString()을 라벨에 표시
	            }
	        }
	    }

	    private void onBrowseExternalFileClicked(Shell shell) {
	    	
	        FileDialog dialog = new FileDialog(shell, SWT.OPEN);
	        dialog.setFilterExtensions(new String[] {"*.java"});
	        String filePath = dialog.open();
	        
	        if (filePath != null) {
	            try {
	            	
	                String content = Files.readString(new File(filePath).toPath(), StandardCharsets.UTF_8);
	                
	                originalCodeText.setText(content);
	                originalCodeText.setEditable(false); // (수정 불가)
	                currentlyLoadedFile = null; 
	                applyChangesCheckbox.setEnabled(false);
	                applyChangesCheckbox.setSelection(false);
	                fileStatusLabel.setText("Loaded: " + new File(filePath).getName());
	                
	                // --- (추가) 라벨 색상을 레드로 변경 ---
	                fileStatusLabel.setForeground(Display.getDefault().getSystemColor(SWT.COLOR_RED));
	                // --- (추가 완료) ---
	                
	            } catch (IOException ioException) {
	                showErrorDialog("File Error", "Could not read external file.");
	            }
	        }
	    }

	    private void onBrowseProjectFileClicked(Shell shell) {
	        
	    	FilteredResourcesSelectionDialog dialog = new FilteredResourcesSelectionDialog(
	            shell, false, 
	            ResourcesPlugin.getWorkspace().getRoot(), 
	            IResource.FILE
	        );
	        
	        dialog.setInitialPattern("*.java");
	        
	        if (dialog.open() == Window.OK) {
	        	
	            Object result = dialog.getFirstResult();
	            
	            if (result instanceof IFile) {
	            	
	                IFile file = (IFile) result;
	                try (InputStream inputStream = file.getContents(true)) {
	                	
	                    byte[] bytes = inputStream.readAllBytes();
	                    
	                    String content = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
	                    
	                    originalCodeText.setText(content);
	                    originalCodeText.setEditable(false); // (수정 불가)
	                    currentlyLoadedFile = file; 
	                    applyChangesCheckbox.setEnabled(true);
	                    applyChangesCheckbox.setSelection(false);
	                    fileStatusLabel.setText("Loaded: " + file.getName());
	                    
	                    // --- (추가) 라벨 색상을 레드로 변경 ---
	                    fileStatusLabel.setForeground(Display.getDefault().getSystemColor(SWT.COLOR_RED));
	                    // --- (추가 완료) ---
	                    
	                } catch (Exception ex) {
	                    showErrorDialog("File Error", "Could not read project file: " + ex.getMessage());
	                }
	            }
	        }
	    }
	    
	 // --- NEW: Start/Stop Ollama 버튼 클릭 시 ---
	    private void onToggleOllamaClicked() {
	        
	        // --- (핵심 수정 3) ---
	        // 버튼의 현재 텍스트를 읽어와서 수행할 작업을 결정
	        String currentButtonText = toggleOllamaButton.getText();
	        
	        if ("모델 종료".equals(currentButtonText)) {
	            // --- STOP 액션 ---
	            
	            if (ollamaProcess != null && ollamaProcess.isAlive()) {
	                // 1. 이 플러그인이 시작한 프로세스인 경우 -> 안전하게 종료
	                ollamaProcess.destroy();
	                // (프로세스가 종료되면 job.waitFor()가 반환되며 UI가 자동으로 업데이트됩니다)
	            } else {
	                // 2. 이 플러그인이 시작한게 아닌 경우 (외부 실행)
	                showErrorDialog("Cannot Stop Process", 
	                    "This Ollama instance was started externally.\n" +
	                    "This plug-in can only stop processes it started.\n\n" +
	                    "Please stop it from your system's task manager or terminal.");
	                // 상태를 다시 한번 체크
	                checkOllamaStatus();
	            }
	            
	        } else {
	            // --- START 액션 ---
	            // (기존 'Start Ollama' 로직과 동일)
	            
	            // 만약의 경우: 버튼이 Start인데 API가 켜져있다면 (외부 실행)
	            if (isOllamaRunning(getOllamaUrlFromPreferences())) {
	                 showErrorDialog("Already Running", "Ollama is already running (externally).\n"
	                         + "This plug-in cannot start a second instance.");
	                 checkOllamaStatus(); // 버튼 상태를 "Stop"으로 다시 수정
	                 return;
	            }
	            
	            String ollamaPath = getStringPreference(PreferenceConstants.P_OLLAMA_PATH);

	            if (ollamaPath.isEmpty()) {
	                showErrorDialog("Preference Error", "Ollama Executable Path must be set in Preferences.");
	                return;
	            }
	            
	            updateUi(() -> {
	                toggleOllamaButton.setText("시작중...");
	                toggleOllamaButton.setEnabled(false);
	                updateStatusUI(SWT.COLOR_GRAY, "모델 시작 중...", false);
	            });
	    
	            Job job = new Job("Start Ollama Service") {
	                @Override
	                protected IStatus run(org.eclipse.core.runtime.IProgressMonitor monitor) {
	                    try {
	                        ProcessBuilder pb = new ProcessBuilder(ollamaPath, "serve");
	                        pb.redirectErrorStream(true); 
	                        ollamaProcess = pb.start();
	    
	                        new Thread(() -> {
	                            try (BufferedReader reader = new BufferedReader(new InputStreamReader(ollamaProcess.getInputStream()))) {
	                                String line;
	                                while ((line = reader.readLine()) != null) {
	                                    System.out.println("OLLAMA_SERVE: " + line);
	                                }
	                            } catch (IOException e) {
	                                System.out.println("Ollama process reader stopped (likely destroyed).");
	                            }
	                        }).start();
	    
	                        String ollamaUrl = getOllamaUrlFromPreferences();
	                        boolean isReady = false;
	                        for (int i = 0; i < 15; i++) {
	                            if (monitor.isCanceled() || (ollamaProcess != null && !ollamaProcess.isAlive())) {
	                                throw new InterruptedException("Ollama process terminated prematurely.");
	                            }
	                            if (isOllamaRunning(ollamaUrl)) {
	                                isReady = true;
	                                break; 
	                            }
	                            Thread.sleep(1000); 
	                        }
	                        
	                        if (isReady) {
	                            updateUi(() -> {
	                                updateStatusUI(SWT.COLOR_DARK_GREEN, "모델 동작 중", true);
	                                toggleOllamaButton.setText("모델 종료");
	                                toggleOllamaButton.setEnabled(true);
	                            });
	                        } else {
	                            throw new IOException("Ollama server failed to start (timeout).");
	                        }
	    
	                        int exitCode = ollamaProcess.waitFor();
	                        
	                        updateUi(() -> {
	                            toggleOllamaButton.setText("모델 시작");
	                            toggleOllamaButton.setEnabled(true);
	                            if (exitCode != 0 && exitCode != 130) { 
	                                updateStatusUI(SWT.COLOR_RED, "모델 종료 (Error)", true);
	                            } else {
	                                updateStatusUI(SWT.COLOR_RED, "모델 종료", true);
	                            }
	                            ollamaProcess = null;
	                        });
	    
	                    } catch (InterruptedException e) {
	                        updateUi(() -> {
	                            updateStatusUI(SWT.COLOR_RED, "모델 종료", true);
	                            toggleOllamaButton.setText("모델 시작");
	                            toggleOllamaButton.setEnabled(true);
	                            ollamaProcess = null;
	                        });
	                    } catch (Exception e) {
	                        updateUi(() -> {
	                            showErrorDialog("모델 시작 실패", e.getMessage());
	                            toggleOllamaButton.setText("모델 시작");
	                            toggleOllamaButton.setEnabled(true);
	                            updateStatusUI(SWT.COLOR_RED, "모델 시작 실패", true);
	                            ollamaProcess = null;
	                        });
	                    }
	                    return Status.OK_STATUS;
	                }
	            };
	            job.setSystem(true);
	            job.schedule();
	        }
	    }
	    // --- END NEW ---

	    /**
	     * (UI 스레드) Ollama 상태 확인을 백그라운드 Job으로 시작
	     */
	    private void checkOllamaStatus() {
	        // 1. UI를 즉시 "확인 중" 상태로 변경
	        updateUi(() -> {
	            updateStatusUI(SWT.COLOR_GRAY, "Checking Ollama status...", false);
	            toggleOllamaButton.setEnabled(false); // 확인 중에는 버튼 비활성화
	        });
	        
	        String ollamaUrl = getOllamaUrlFromPreferences();

	        Job statusJob = new Job("Check Ollama Status") {
	            @Override
	            protected IStatus run(org.eclipse.core.runtime.IProgressMonitor monitor) {
	                // 2. (네트워크) 백그라운드에서 실제 상태 확인
	                boolean isApiRunning = isOllamaRunning(ollamaUrl);
	                
	                // 3. (UI 업데이트) 결과를 UI 스레드에서 반영
	                updateUi(() -> {
	                    toggleOllamaButton.setEnabled(true); // 버튼 다시 활성화
	                    
	                    if (isApiRunning) {
	                        // --- (핵심 수정 1) ---
	                        // API가 켜져있음을 확인 -> 버튼을 "Stop"으로 설정
	                        updateStatusUI(SWT.COLOR_DARK_GREEN, "모델 동작 중", true);
	                        toggleOllamaButton.setText("모델 종료");
	                        
	                    } else {
	                        // --- (핵심 수정 2) ---
	                        // API가 꺼져있음을 확인 -> 버튼을 "Start"로 설정
	                        updateStatusUI(SWT.COLOR_RED, "Ollama is Not Running", true);
	                        toggleOllamaButton.setText("모델 시작");
	                        
	                        // 만약 플러그인이 켠 프로세스가 비정상적으로 남아있다면(API는 죽었는데), 강제 종료
	                        if (ollamaProcess != null && ollamaProcess.isAlive()) {
	                            ollamaProcess.destroy();
	                        }
	                        ollamaProcess = null;
	                    }
	                });
	                return Status.OK_STATUS;
	            }
	        };
	        
	        statusJob.setSystem(true); // 사용자에게 보이지 않는 시스템 작업
	        statusJob.schedule();
	    }

	    /**
	     * (네트워크 작업 - Blocking) Ollama가 실행 중인지 루트(/) 엔드포인트로 확인
	     * @param ollamaUrl
	     * @return 실행 중이면 true
	     */
	    private boolean isOllamaRunning(String ollamaUrl) {
	        try {
	            HttpRequest request = HttpRequest.newBuilder()
	                    .uri(URI.create(ollamaUrl + "/")) // 루트 엔드포인트
	                    .timeout(Duration.ofSeconds(3)) // 짧은 타임아웃
	                    .GET()
	                    .build();
	            
	            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	            
	            System.out.println("StatusCode = " + response.statusCode());
	            
	            // "Ollama is running" 문자열을 포함하고 상태 코드가 200이면 성공
	            return response.statusCode() == 200 && response.body().contains("Ollama is running");
	            
	        } catch (Exception e) {
	            // HttpConnectException, HttpTimeoutException 등 모든 예외는 '실행 중 아님'으로 간주
	            return false;
	        }
	    }
	    
	    /**
	     * (UI 스레드) 상태 표시 UI를 업데이트하는 헬퍼 메소드
	     */
	    private void updateStatusUI(int swtColor, String text, boolean enableRefresh) {
	        // UI가 아직 생성되지 않았거나, 뷰가 닫혔을 경우를 대비
	        if (statusCircleLabel == null || statusCircleLabel.isDisposed()) {
	            return;
	        }
	        
	        Display display = Display.getDefault();
	        Color color = display.getSystemColor(swtColor);
	        
	        statusCircleLabel.setForeground(color);
	        statusTextLabel.setText(text);
	        refreshButton.setEnabled(enableRefresh);
	    }
	    
	    // --- END NEW ---
	    
	    /**
	     * (네트워크 작업) Ollama에 모델이 있는지 확인 (/api/show)
	     */
	    private boolean isModelAvailable(String ollamaUrl, String modelName) throws Exception {
	        String jsonPayload = String.format("{\"name\": \"%s\"}", modelName);
	        
	        java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
	                .uri(java.net.URI.create(ollamaUrl + "/api/show"))
	                .POST(java.net.http.HttpRequest.BodyPublishers.ofString(jsonPayload))
	                .timeout(java.time.Duration.ofSeconds(5))
	                .build();
	        
	        try {
	            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	            
	            if (response.statusCode() == 200) {
	                return true; // 모델 존재
	            } else if (response.statusCode() == 404) {
	                // 모델이 없음
	                updateUi(() -> showErrorDialog(
	                    "Model Not Found",
	                    String.format("Model '%s' is not found.\nPlease pull it first using:\n\nollama pull %s", modelName, modelName)
	                ));
	                return false;
	            } else {
	                throw new RuntimeException("Ollama server error: " + response.statusCode());
	            }
	        } catch (Exception e) {
	            updateUi(() -> showErrorDialog(
	                "Ollama Not Running",
	                "Ollama server is not running or the URL is incorrect.\n" +
	                "Please start Ollama or check the URL in Preferences."
	            )); 
	            return false;
	        }
	    }

	    /**
	     * (네트워크 작업) Ollama에 코드 생성 요청 (/api/generate)
	     */
	    private String callOllamaGenerateApi(String ollamaUrl, String modelName, String prompt) throws Exception {
	    	String jsonPayload = String.format(
	                "{\n" +
	                "  \"model\": \"%s\",\n" +
	                "  \"prompt\": %s,\n" +
	                "  \"stream\": false\n" +
	                "}",
	                modelName, escapeStringForJson(prompt)); // prompt를 JSON 문자열로 이스케이프

	        HttpRequest request = HttpRequest.newBuilder()
	                .uri(java.net.URI.create(ollamaUrl + "/api/generate"))
	                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
	                .header("Content-Type", "application/json")
	                .timeout(java.time.Duration.ofMinutes(5)) // 생성 시간이 걸릴 수 있으므로 타임아웃을 길게 설정
	                .build();
	        
	        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

	        if (response.statusCode() != 200) {
	            throw new RuntimeException("Ollama API error: " + response.body());
	        }
	        
	        // Ollama 응답(JSON)에서 "response" 필드만 추출
	        return parseResponse(response.body());
	    }

	 // --- NEW: 포맷팅 헬퍼 메소드들 ---

	    /**
	     * "2. Eclipse 포맷터"를 적용합니다.
	     */
	    private String formatEclipse(String rawCode) {
	        Map<String, String> options = JavaCore.getOptions();
	        CodeFormatter formatter = ToolFactory.createCodeFormatter(options, ToolFactory.M_FORMAT_EXISTING);
	        IDocument document = new org.eclipse.jface.text.Document(rawCode);
	        
	        try {
	            TextEdit edit = formatter.format(CodeFormatter.K_COMPILATION_UNIT, rawCode, 0, rawCode.length(), 0, null);
	            if (edit == null) { return rawCode; } // 포맷팅 실패
	            edit.apply(document);
	            return document.get();
	        } catch (Exception e) {
	            System.err.println("Exception during Eclipse code formatting: " + e.getMessage());
	            return rawCode; // 예외 발생 시 원본 코드 반환
	        }
	    }

	    /**
	     * "3. 개인 (줄 맞춤)"을 적용합니다.
	     * (setter 메소드의 괄호 앞 정렬)
	     */
	    private String formatCustomAlign(String rawCode, String configFilePath) {
	    	// 1. 설정 파일 로드
	        Properties config = new Properties();
	        if (configFilePath != null && !configFilePath.isEmpty()) {
	            try (FileReader reader = new FileReader(configFilePath)) {
	                config.load(reader);
	            } catch (FileNotFoundException e) {
	                // 파일이 없으면 에러를 띄우고 원본 반환
	                updateUi(() -> showErrorDialog("Format File Not Found", "Custom format file not found:\n" + configFilePath));
	                return rawCode;
	            } catch (Exception e) {
	                // 파일 읽기 실패 시
	                updateUi(() -> showErrorDialog("Format File Error", "Error reading format file:\n" + e.getMessage()));
	                return rawCode;
	            }
	        } else if (formatterCombo.getText().equals(FORMAT_CUSTOM_ALIGN)) {
	            // "개인"이 선택되었는데 파일 경로가 비어있으면 에러
	            updateUi(() -> showErrorDialog("Format File Missing", "Please set the Custom Formatter File path in Preferences."));
	            return rawCode;
	        }

	        // 2. 설정 파일의 규칙을 읽어옵니다. (없으면 기본값 사용)
	        boolean alignSetters = Boolean.parseBoolean(config.getProperty("align.setter.parentheses", "true"));
	        String beforeParen = config.getProperty("space.before.setter.paren", " ( ");
	        String afterParen = config.getProperty("space.after.setter.paren", " );");

	        // 3. 포맷팅 로직 (정규식 파서)
	        StringBuilder output = new StringBuilder();
	        String[] lines = rawCode.split("\n");
	        Pattern setterPattern = Pattern.compile("^(\\s*)(\\S+\\.set\\w+)(\\s*\\()(.*)(\\);)$");
	        
	        List<String> blockLines = new ArrayList<>();
	        List<Matcher> blockMatchers = new ArrayList<>();

	        for (String line : lines) {
	            Matcher m = setterPattern.matcher(line);
	            if (m.find()) {
	                blockLines.add(line);
	                blockMatchers.add(m);
	            } else {
	                // setter 라인이 아니면, 지금까지 모은 블록을 처리
	                processSetterBlock(output, blockLines, blockMatchers, config, alignSetters, beforeParen, afterParen);
	                output.append(line).append("\n");
	            }
	        }
	        processSetterBlock(output, blockLines, blockMatchers, config, alignSetters, beforeParen, afterParen);
	        
	        if (output.length() > 0) {
	            output.setLength(output.length() - 1);
	        }
	        return output.toString();
	    }
	    
	    /**
	     * formatCustomAlign의 헬퍼 메소드.
	     * 연속된 setter 라인 블록을 찾아 정렬하고 output에 추가합니다.
	     */
	    private void processSetterBlock(StringBuilder output, List<String> blockLines, List<Matcher> blockMatchers, 
                Properties config, boolean alignSetters, String beforeParen, String afterParen) {
	    	if (blockLines.isEmpty()) {
	            return;
	        }

	        int maxSetterLength = 0;
	        if (alignSetters) { // 정렬 옵션이 켜져 있을 때만 최대 길이 계산
	            for (Matcher m : blockMatchers) {
	                maxSetterLength = Math.max(maxSetterLength, m.group(2).length());
	            }
	        }

	        for (int i = 0; i < blockLines.size(); i++) {
	            Matcher m = blockMatchers.get(i);
	            String indent = m.group(1);
	            String setterPart = m.group(2);
	            String args = m.group(4).trim(); // 인자 좌우 공백 제거
	            
	            String padding = "";
	            if (alignSetters) { // 정렬 옵션이 켜져 있을 때만 패딩 추가
	                int paddingSize = maxSetterLength - setterPart.length();
	                padding = " ".repeat(paddingSize); // Java 11+
	            }
	            
	            // 설정 파일에서 읽어온 값으로 라인 재조립
	            output.append(indent)
	                  .append(setterPart)
	                  .append(padding)
	                  .append(beforeParen)
	                  .append(args)
	                  .append(afterParen)
	                  .append("\n");
	        }
	        
	        blockLines.clear();
	        blockMatchers.clear();
	    }
	    
	    // --- END NEW ---
	    
	    
	    
	    // --- 유틸리티 메소드 ---
	    
	    private String buildPrompt(String originalCode, String instruction, String mode, List<String> contextChunks) {
	    	
	    	StringBuilder contextBuilder = new StringBuilder();
	        if (contextChunks != null && !contextChunks.isEmpty()) {
	            contextBuilder.append("### RELEVANT CONTEXT FROM PROJECT:\n");
	            for (String chunk : contextChunks) {
	                contextBuilder.append(chunk).append("\n---\n");
	            }
	            contextBuilder.append("### END OF CONTEXT\n\n");
	        }
	    	
	        // """ 대신 일반 String.format과 \n (줄바꿈)을 사용합니다.
	    	if (MODE_ANALYZE.equals(mode)) {
	            // 분석/설명 모드 프롬프트
	            return String.format(
	                "You are a helpful Java code analysis assistant.\n" +
	                "Analyze the following code based on the user's instruction/question.\n" +
	                "Provide a clear and concise explanation or analysis as plain text.\n\n" +
	                "### CODE TO ANALYZE:\n" +
	                "%s\n\n" +
	                "### INSTRUCTION / QUESTION:\n" + 
	                "%s\n\n" +
	                "### ANALYSIS RESULT:\n", 
	                originalCode, instruction);
	                
	        } else { // 기본값: 리팩토링 모드
	            // 기존 리팩토링 프롬프트
	            return String.format(
	                "You are a helpful Java refactoring assistant.\n" +
	                "Modify the original code based on the user's instructions.\n" +
	                "Only output the modified Java code, without any introduction, explanation, or markdown formatting (like ```java).\n\n" + // 마크다운 제외 강조
	                "### ORIGINAL CODE:\n" +
	                "%s\n\n" +
	                "### INSTRUCTIONS:\n" +
	                "%s\n\n" +
	                "### MODIFIED CODE:\n",
	                originalCode, instruction);
	        }
	    }
	    
	    /**
	     * (수정됨) 환경설정에서 원하는 키의 값을 가져옵니다.
	     */
	    private String getStringPreference(String key) { // (메소드명 변경)
	        IPreferenceStore store = Activator.getDefault().getPreferenceStore();
	        return store.getString(key);
	    }

	    private String getOllamaUrlFromPreferences() {
	        // Activator를 통해 플러그인의 PreferenceStore에 접근
//	        IPreferenceStore store = Activator.getDefault().getPreferenceStore();
//	        return store.getString(PreferenceConstants.P_OLLAMA_URL);
	    	return getStringPreference(PreferenceConstants.P_OLLAMA_URL);
	    }

	    /**
	     * Ollama의 JSON 응답에서 "response" 필드의 값을 추출하고
	     * 이스케이프 문자(\n, \t, \" 등)를 변환합니다.
	     * (외부 라이브러리 의존성 없음)
	     *
	     * @param jsonResponse Ollama에서 받은 원본 JSON 문자열
	     * @return 추출 및 변환이 완료된 코드 문자열
	     */
	    private String parseResponse(String jsonResponse) {
	        try {
	            // "response" 필드의 값을 캡처하는 정규식
	            // (필드 값 안의 이스케이프된 따옴표 \" 를 올바르게 처리)
	            java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
	                "\"response\"\\s*:\\s*\"((?:\\\\\"|[^\"])*)\"", 
	                java.util.regex.Pattern.DOTALL
	            );
	            java.util.regex.Matcher matcher = pattern.matcher(jsonResponse);

	            if (matcher.find()) {
	                String escapedString = matcher.group(1);

	                // Java의 replace를 사용해 기본적인 이스케이프 문자를 직접 변환
	                return escapedString.replace("\\\"", "\"")  // \" -> "
	                                  .replace("\\n", "\n")    // \n -> (줄바꿈)
	                                  .replace("\\t", "\t")    // \t -> (탭)
	                                  .replace("\\r", "\r")    // \r -> (캐리지 리턴)
	                                  .replace("\\\\", "\\");   // \\ -> \
	            }
	            
	            // "response" 필드를 찾지 못한 경우
	            return "Error: Could not parse response from Ollama. Raw: " + jsonResponse;
	            
	        } catch (Exception e) {
	            return "Error parsing JSON: " + e.getMessage();
	        }
	    }
	    
	    // UI 업데이트용 헬퍼
	    private void updateUi(Runnable runnable) {
	        Display.getDefault().asyncExec(runnable);
	    }
	    
	    private void showErrorDialog(String title, String message) {
	        MessageDialog.openError(getSite().getShell(), title, message);
	    }
	    
	    private void setUiLoading(boolean isLoading) {
	        generateButton.setEnabled(!isLoading);
	        statusLabel.setText(isLoading ? "Generating code... (Please wait)" : "");
	    }
	    
	    // JSON 페이로드에 맞게 문자열을 이스케이프
	    private String escapeStringForJson(String str) {
	        return "\"" + str.replace("\\", "\\\\")
	                          .replace("\"", "\\\"")
	                          .replace("\b", "\\b")
	                          .replace("\f", "\\f")
	                          .replace("\n", "\\n")
	                          .replace("\r", "\\r")
	                          .replace("\t", "\\t") + "\"";
	    }

	    @Override
	    public void setFocus() {
	        originalCodeText.setFocus();
	    }
	    
	    /**
	     * (네트워크 작업) Ollama를 호출하여 텍스트의 임베딩 벡터를 가져옵니다.
	     * (이 메소드는 매우 느릴 수 있습니다! ProjectResourceVisitor에서 호출됩니다.)
	     */
	    public float[] getEmbedding(String text) throws Exception {
	        String ollamaUrl = getOllamaUrlFromPreferences();
	        String jsonPayload = String.format(
	            "{\n  \"model\": \"%s\",\n  \"prompt\": %s\n}",
	            EMBEDDING_MODEL, escapeStringForJson(text));

	        HttpRequest request = HttpRequest.newBuilder()
	                .uri(URI.create(ollamaUrl + "/api/embeddings"))
	                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
	                .header("Content-Type", "application/json")
	                .timeout(Duration.ofMinutes(1))
	                .build();

	        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
	        if (response.statusCode() != 200) {
	            throw new RuntimeException("Ollama Embeddings API error: " + response.body());
	        }

	        // 간단한 정규식 파서 (Gson/Jackson 권장)
	        Pattern p = Pattern.compile("\"embedding\"\\s*:\\s*\\[([^\\]]+)\\]");
	        Matcher m = p.matcher(response.body());
	        if (m.find()) {
	            String[] numbers = m.group(1).split(",");
	            float[] vector = new float[numbers.length];
	            for (int i = 0; i < numbers.length; i++) {
	                vector[i] = Float.parseFloat(numbers[i]);
	            }
	            return vector;
	        } else {
	            throw new IOException("Could not parse embedding vector.");
	        }
	    }
	  
	    /**
	     * (구현) 간단한 텍스트 청크 분할기 (JDT 의존성 없이)
	     * (더 나은 구현을 위해 Apache Tika나 Java 텍스트 분할 라이브러리 고려)
	     */
	    private List<String> splitIntoChunks(String content) {
	        List<String> chunks = new ArrayList<>();
	        // 간단한 예: 빈 줄(\n\n)을 기준으로 문단 분할
	        String[] paragraphs = content.split("(\\r?\\n){2,}"); 
	        for (String p : paragraphs) {
	            String trimmed = p.trim();
	            if (!trimmed.isEmpty()) {
	                chunks.add(trimmed);
	            }
	        }
	        return chunks;
	    }

	    /**
	     * (구현) RAG 인덱싱을 위한 파일 방문자 (IResourceVisitor)
	     */
	    class ProjectResourceVisitor implements IResourceVisitor {
	        private IndexWriter luceneWriter;
	        private org.eclipse.core.runtime.IProgressMonitor monitor;
	        private int indexedFileCount = 0;

	        public ProjectResourceVisitor(IndexWriter writer, org.eclipse.core.runtime.IProgressMonitor monitor) {
	            this.luceneWriter = writer;
	            this.monitor = monitor;
	        }

	        @Override
	        public boolean visit(IResource resource) throws CoreException {
	            if (monitor.isCanceled()) return false; 

	            if (resource.getType() == IResource.FILE) {
	                String extension = resource.getFileExtension();
	                
	                // (설정 가능) .java, .md, .txt, .properties 파일 등을 인덱싱
	                if (extension != null && ("java".equals(extension) || "md".equals(extension) || "txt".equals(extension) || "properties".equals(extension))) {
	                    
	                    // (주의!) UI 스레드에서 getEmbedding을 호출하면 안되므로
	                    // ProjectResourceVisitor 자체는 Job 스레드에서 실행되어야 함 (현재 로직은 OK)
	                    try {
	                        monitor.setTaskName("Indexing: " + resource.getName());
	                        String content = Files.readString(resource.getLocation().toFile().toPath(), StandardCharsets.UTF_8);
	                        
	                        List<String> chunks = splitIntoChunks(content);
	                        
	                        for (String chunk : chunks) {
	                            if (chunk.isEmpty()) continue;
	                            
	                            // (네트워크 호출!)
	                            float[] vector = getEmbedding(chunk);
	                            
	                            Document doc = new Document();
	                            doc.add(new KnnVectorField("vector", vector));
	                            doc.add(new StoredField("text", chunk));
	                            doc.add(new StoredField("path", resource.getFullPath().toString()));
	                            luceneWriter.addDocument(doc);
	                        }
	                        indexedFileCount++;
	                        
	                    } catch (Exception e) {
	                        // 한 파일 실패 시에도 계속 진행
	                        System.err.println("Failed to index file: " + resource.getName() + " - " + e.getMessage());
	                    }
	                }
	            }
	            return true; // 계속 방문
	        }
	        
	        public int getIndexedFileCount() {
	            return indexedFileCount;
	        }
	    }
	
}
