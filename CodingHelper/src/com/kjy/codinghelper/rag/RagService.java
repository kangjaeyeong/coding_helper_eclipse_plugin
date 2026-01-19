package com.kjy.codinghelper.rag;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IResourceVisitor;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jface.preference.IPreferenceStore;

import com.kjy.codinghelper.parser.JavaStructureParser;
import com.kjy.codinghelper.preferences.PreferenceConstants;

import codinghelper.Activator;

public class RagService {

    private static final String EMBEDDING_MODEL = "nomic-embed-text";
    private final Path luceneIndexDir;
    private final HttpClient httpClient;
    
    private static final Object INDEXING_JOB_FAMILY = new Object();

    public RagService() {
        // 인덱스 저장 경로 설정
        this.luceneIndexDir = java.nio.file.Path.of(Activator.getDefault().getStateLocation().append("lucene-index").toOSString());
        
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(20))
                .build();
        
        System.out.println();
    }

    // --- 인덱싱 기능 (PreferencePage에서 호출) ---
    
    public void runIndexingJob() {
    	
    	// 1. 이미 실행 중인 인덱싱 작업이 있는지 확인
        Job[] jobs = Job.getJobManager().find(INDEXING_JOB_FAMILY);
    	
        if (jobs.length > 0) {
            // 이미 돌고 있다면 그냥 무시 (또는 사용자에게 알림)
            System.out.println("Indexing is already running. Skipping new request.");
            return;
        }
    	
        Job job = new Job("Building RAG Index...") {
        	
        	// 2. 이 Job이 우리 가족(Family)임을 표시
            @Override
            public boolean belongsTo(Object family) {
                return family == INDEXING_JOB_FAMILY;
            }
        	
            @Override
            protected IStatus run(IProgressMonitor monitor) {
                try {
                    // 1. 저장된 프로젝트 목록 가져오기
                    IPreferenceStore store = Activator.getDefault().getPreferenceStore();
                    String projectListStr = store.getString(PreferenceConstants.P_RAG_TARGET_PROJECTS);
                    List<String> targetProjects = Arrays.asList(projectListStr.split(";"));

                    if (targetProjects.isEmpty() || (targetProjects.size() == 1 && targetProjects.get(0).isEmpty())) {
                        return Status.OK_STATUS; // 선택된 프로젝트 없음
                    }

                    monitor.beginTask("Indexing projects...", IProgressMonitor.UNKNOWN);

                    // 2. Lucene Writer 열기
                    try (Directory dir = FSDirectory.open(luceneIndexDir);
                         IndexWriter writer = new IndexWriter(dir, new IndexWriterConfig(new StandardAnalyzer()))) {
                        
                        writer.deleteAll(); // 기존 인덱스 초기화

                        // 3. 선택된 프로젝트들 순회
                        for (String projectName : targetProjects) {
                            IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject(projectName);
                            if (project.exists() && project.isOpen()) {
                                monitor.setTaskName("Indexing project: " + projectName);
                                // 방문자 패턴으로 파일 스캔
                                project.accept(new ProjectResourceVisitor(writer, monitor));
                            }
                        }
                        
                        monitor.setTaskName("Committing index...");
                        writer.commit();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    return new Status(IStatus.ERROR, "com.example.ollamarefactor", "Indexing failed", e);
                }
                return Status.OK_STATUS;
            }
        };
        job.setUser(true);
        job.schedule();
    }

    // --- 검색 기능 (View에서 호출) ---
    public List<String> searchIndex(String queryText, int topK) {
        List<String> results = new ArrayList<>();
        try {
            float[] queryVector = getEmbedding(queryText);
            
            try (Directory dir = FSDirectory.open(luceneIndexDir);
                 DirectoryReader reader = DirectoryReader.open(dir)) {
                
                IndexSearcher searcher = new IndexSearcher(reader);
                KnnVectorQuery query = new KnnVectorQuery("vector", queryVector, topK);
                TopDocs topDocs = searcher.search(query, topK);
                
                for (int i = 0; i < topDocs.scoreDocs.length; i++) {
                    Document doc = searcher.doc(topDocs.scoreDocs[i].doc);
                    results.add(doc.get("text"));
                }
            }
        } catch (Exception e) {
            System.err.println("RAG Search Error: " + e.getMessage());
        }
        return results;
    }

    // --- 내부 헬퍼 ---

    private float[] getEmbedding(String text) throws Exception {
        String ollamaUrl = Activator.getDefault().getPreferenceStore().getString(PreferenceConstants.P_OLLAMA_URL);
        String jsonPayload = String.format("{\"model\": \"%s\", \"prompt\": %s}", EMBEDDING_MODEL, escapeStringForJson(text));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ollamaUrl + "/api/embeddings"))
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                .header("Content-Type", "application/json")
                .timeout(Duration.ofMinutes(1))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        
        if (response.statusCode() != 200) throw new RuntimeException("Embedding API error");

        Pattern p = Pattern.compile("\"embedding\"\\s*:\\s*\\[([^\\]]+)\\]");
        Matcher m = p.matcher(response.body());
        if (m.find()) {
            String[] parts = m.group(1).split(",");
            float[] vector = new float[parts.length];
            for (int i = 0; i < parts.length; i++) vector[i] = Float.parseFloat(parts[i]);
            return vector;
        }
        throw new IOException("Invalid embedding response");
    }

    private String escapeStringForJson(String str) {
        return "\"" + str.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }

    // --- 파일 방문자 ---
    class ProjectResourceVisitor implements IResourceVisitor {
        
    	private IndexWriter luceneWriter;
        private IProgressMonitor monitor;
        
        private JavaStructureParser javaParser = new JavaStructureParser();

        public ProjectResourceVisitor(IndexWriter writer, IProgressMonitor monitor) {
            this.luceneWriter = writer;
            this.monitor = monitor;
        }

        @Override
        public boolean visit(IResource resource) throws CoreException {
            
        	if (monitor.isCanceled()) return false;
        	
            if (resource.getType() == IResource.FILE) {
            	
                String ext = resource.getFileExtension();
                
             // .java 파일만 특별 대우
                if (ext != null && "java".equals(ext)) {
                    try {
                        monitor.setTaskName("Indexing Java: " + resource.getName());
                        String content = Files.readString(resource.getLocation().toFile().toPath(), StandardCharsets.UTF_8);
                        
                        // --- MODIFIED: JavaParser를 이용한 스마트 청킹 ---
                        List<String> chunks = javaParser.parse(content);
                        // ---------------------------------------------
                        
                        for (String chunk : chunks) {
                            if (chunk.trim().isEmpty()) continue;
                            
                            float[] vector = getEmbedding(chunk);
                            
                            Document doc = new Document();
                            doc.add(new KnnVectorField("vector", vector));
                            doc.add(new StoredField("text", chunk));
                            // 메타데이터로 메소드명 등을 추가하면 더 좋음
                            doc.add(new StoredField("path", resource.getFullPath().toString()));
                            
                            // (선택) 텍스트 검색을 위해 인덱싱 (벡터 검색 외에 키워드 검색도 가능하게 함)
                            // doc.add(new TextField("body", chunk, Store.NO)); 
                            
                            luceneWriter.addDocument(doc);
                        }
                        
                    } catch (Exception e) {
                        System.err.println("Error indexing java file: " + e.getMessage());
                    }
                }
                
                else if (ext != null && ("md".equals(ext) || "txt".equals(ext))) {
                    try {
                        String content = Files.readString(resource.getLocation().toFile().toPath(), StandardCharsets.UTF_8);
                        // 간단히 파일 전체를 하나의 청크로 처리 (실무에선 분할 필요)
                        if (!content.trim().isEmpty()) {
                            float[] vector = getEmbedding(content);
                            Document doc = new Document();
                            doc.add(new KnnVectorField("vector", vector));
                            doc.add(new StoredField("text", content));
                            doc.add(new StoredField("path", resource.getFullPath().toString()));
                            luceneWriter.addDocument(doc);
                        }
                    } catch (Exception e) {
                        // 개별 파일 에러는 무시하고 진행
                    }
                }
            }
            return true;
        }
    }
}
