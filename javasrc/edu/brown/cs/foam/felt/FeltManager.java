/********************************************************************************/
/*                                                                              */
/*              FeltManager.java                                                */
/*                                                                              */
/*      description of class                                                    */
/*                                                                              */
/********************************************************************************/
/*      Copyright 2025 Brown University -- Steven P. Reiss                    */
/*********************************************************************************
 *  Copyright 2025, Brown University, Providence, RI.                            *
 *                                                                               *
 *                        All Rights Reserved                                    *
 *                                                                               *
 * This program and the accompanying materials are made available under the      *
 * terms of the Eclipse Public License v1.0 which accompanies this distribution, *
 * and is available at                                                           *
 *      http://www.eclipse.org/legal/epl-v10.html                                *
 *                                                                               *
 ********************************************************************************/



package edu.brown.cs.foam.felt;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import edu.brown.cs.foam.fide.FideSystem;
import edu.brown.cs.foam.foam.FoamElementManager;
import edu.brown.cs.foam.foam.FoamElement;
import edu.brown.cs.foam.foam.FoamException;
import edu.brown.cs.foam.foam.FoamProjectManager;
import edu.brown.cs.foam.foam.FoamSpecManager;
import edu.brown.cs.ivy.file.IvyFile;
import edu.brown.cs.ivy.file.IvyLog;


public class FeltManager implements FoamElementManager,
      FeltConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private FideSystem      foam_main;
private FoamProjectManager project_manager;

private Map<File,DocumentInfo>  document_map;
private List<Pattern>   ignore_files;
private List<Pattern>   use_files;



/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

public FeltManager(FideSystem sys)
{
   foam_main = sys;
   project_manager = foam_main.getProjectManager();
   document_map = new HashMap<>();
   
   ignore_files = new ArrayList<>();
   use_files = new ArrayList<>();
   
   loadProject();
}



/********************************************************************************/
/*                                                                              */
/*      Methods to update project                                               */
/*                                                                              */
/********************************************************************************/

public void setProject()
{
   document_map.clear();
   loadProject();
   loadIgnores();
}


private void loadProject() 
{
   try {
      File f1 = project_manager.getResourcesDirectory();
      f1.mkdirs();
      if (f1.exists() && f1.isDirectory()) {
         DocumentInfo dir = new DocumentInfo(f1,FoamDocumentType.RESOURCE);
         document_map.put(f1,dir);
         for (File fx : f1.listFiles()) {
            if (fx.getName().startsWith(".")) continue;
            if (ignoreFile(fx)) continue;
            DocumentInfo di = new DocumentInfo(fx,FoamDocumentType.RESOURCE);
            document_map.put(fx,di);
          }
       }
      File f2 = project_manager.getSpecificationDirectory();
      f2.mkdirs();
      if (f2.exists() && f2.isDirectory()) {
         for (File fx : f2.listFiles()) {
            String nm = fx.getName();
            FoamDocumentType fdt = SPEC_FILES.get(nm);
            int idx1 = nm.lastIndexOf(".");
            if (idx1 > 0) nm = nm.substring(0,idx1);
            if (fdt != null) {
               DocumentInfo di = new DocumentInfo(fx,fdt);
               document_map.put(fx,di);
             }
          }
       }
      File f3 = project_manager.getLibDirectory();
      f3.mkdirs();
      if (f3.exists() && f3.isDirectory()) {
         DocumentInfo dil = new DocumentInfo(f3,FoamDocumentType.LIBRARY);
         document_map.put(f3,dil);
         for (File fx : f3.listFiles()) {
            if (fx.getName().startsWith(".")) continue;
            if (ignoreFile(fx)) continue;
            DocumentInfo di = new DocumentInfo(fx,FoamDocumentType.LIBRARY);
            document_map.put(fx,di);
          }
       }
      File f4 = project_manager.getUIDirectory();
      f4.mkdirs();
      if (f4.exists() && f4.isDirectory()) {
         DocumentInfo di = new DocumentInfo(f4,FoamDocumentType.USER_INTERFACE);
         document_map.put(f4,di);
       }
      File f5 = project_manager.getDesignDirectory();
      f5.mkdirs();
      if (f5.exists() && f5.isDirectory()) {
         DocumentInfo di = new DocumentInfo(f5,FoamDocumentType.DESIGN);
         document_map.put(f5,di);
       }
      File f6 = project_manager.getTestsDirectory();
      f6.mkdirs();
      if (f6.exists() && f6.isDirectory()) {
         DocumentInfo di = new DocumentInfo(f6,FoamDocumentType.TEST_CASE);
         document_map.put(f6,di);
       }
    }
   catch (FoamException e) {
      return;           // no project yet
    }
   
}



/********************************************************************************/
/*                                                                              */
/*      Access methods                                                          */
/*                                                                              */
/********************************************************************************/

@Override public FeltElement getRootElement(String filename) throws FoamException
{
   File file = getDocumentPath(filename);
   DocumentInfo di = document_map.get(file);
   if (di == null) {
      throw new FoamException("File " + filename + " not found");
    }
   FeltElement root = di.getRootElement();
   if (root != null) return root;
   
   // parse the document if opened the first time
   switch (di.getType()) {
      case ARCHITECTURE :
      case DESCRIPTION :
      case OVERVIEW :
         String enm = di.getFile().getName();
         int idx = enm.indexOf(".");
         if (idx > 0) enm = enm.substring(0,idx); 
         root = new FeltElement(getProjectName(),
               "@#Specification." + enm,
               FoamElementType.DOCUMENT);
         FeltSectionParser sectpar = new FeltSectionParser(this,
               di.getFile(),di.getElementType(),root);
         root = sectpar.parse();  // outline document
         break;
      case LIBRARY :
      case RESOURCE :
      case SCENARIO :
         FeltDirectoryParser fdp = new FeltDirectoryParser(this,file);
         root = fdp.parse();
         break;
      case FEATURES :
      case REQUIREMENTS : 
         FeltOutlineParser outpar = new FeltOutlineParser(this,di.getFile());
         root = outpar.parse();  // outline document
         break;
      case TEST_CASE :
      case DESIGN :
         File dir = di.getFile();
         if (dir.exists() && dir.isDirectory()) {
            root = new FeltElement(project_manager.getProjectName(),
                  dir.getName(),
                  FoamElementType.DOCUMENT);
            root.setFile(dir);
            for (File f : dir.listFiles()) {
               if (f.getName().endsWith(".java")) {
                  FeltJavaParser javapar = new FeltJavaParser(f);
                  javapar.parse(root);
                }
             }
          }
         break;
      case USER_INTERFACE :
         FeltDirectoryParser uip = new FeltDirectoryParser(this,file);
         root = uip.parseUI();
         break;
      default :
         throw new FoamException("Can't find root element for document type " +
               di.getType());
    }
   di.setRootElement(root);
   
   return root;
}



@Override public void addCommentsFromLLM(String file)
   throws FoamException
{
   throw new FoamException("Not implement yet");
}


String getProjectName()
{
   try {
      return project_manager.getProjectName();
    }
   catch (FoamException e) {
      return null;
    }
}



/********************************************************************************/
/*                                                                              */
/*      Update a document                                                       */
/*                                                                              */
/********************************************************************************/

@Override public void updateDocument(String filename,String content)
   throws FoamException
{
   if (filename == null) {
      throw new FoamException("File must be specified on updateDocument");
    }
   
   File file = getDocumentPath(filename);
   DocumentInfo di = document_map.get(file);
   if (di == null) {
      di = setupFile(file);
      if (di == null) {     
         throw new FoamException("File " + file + 
               " is not known to the system");
       }
    }
   
   if (!file.isDirectory() && content != null) {
      if (!content.endsWith("\n")) content += "\n";
      try (FileWriter fw = new FileWriter(di.getFile())) {
         fw.write(content);
       }
      catch (IOException e) {
         IvyLog.logE("FELT","Problem updating file",e);
       }
    }
   else {
      updateDirectory(file);
    }
   
   di.setRootElement(null);
   
   FoamSpecManager sm = foam_main.getSpecManager();
   sm.noteEdited(file.getPath());
}


@Override public void removeDocument(String filename)
   throws FoamException
{
   if (filename == null) {
      throw new FoamException("File must be specified on updateDocument");
    }
   
   File file = getDocumentPath(filename);
   DocumentInfo di = document_map.get(file);
   if (di == null) return;
   if (!file.isDirectory()) {
      di.getFile().delete();
      document_map.remove(file);
    }
   else {
      updateDirectory(file);
      File f2 = new File(filename);
      if (f2.exists()) {
         f2.delete();
       }
    }
   
   di.setRootElement(null);
   
   FoamSpecManager sm = foam_main.getSpecManager();
   sm.noteEdited(file.getPath());
}



private DocumentInfo setupFile(File f)
{
   FoamDocumentType typ = SPEC_FILES.get(f.getName());
   if (typ == null) return null;
   DocumentInfo di = new DocumentInfo(f,typ);
   document_map.put(f,di);
   
   return di;
}


private void updateDirectory(File dir)
{
   File f1 = new File(dir,MODIFIED_NAME);
   try (FileWriter fw = new FileWriter(f1)) {
      fw.write(System.currentTimeMillis() + "\n");
    }
   catch (IOException e) {
      IvyLog.logE("FELT","Problem updating modified time",e);
    }
}


/********************************************************************************/
/*                                                                              */
/*      Find element                                                            */
/*                                                                              */
/********************************************************************************/

@Override public FeltElement getElement(String name) throws FoamException
{
   Matcher m1 = RQMTS_ITEM.matcher(name);
   Matcher m2 = FEATURES_ITEM.matcher(name);
   if (m1.matches()) {
      name = "requirements." + name;
    }
   else if (m2.matches()) {
      name = "features." + name;
    }
   
   File f1 = getDocumentPath(name);
   FeltElement root = getRootElement(f1.getPath());
   
   int idx = name.indexOf(".");
   if (idx < 0) return root;
   String ename = name.substring(idx+1);
   FeltElement fe = findElement(root,ename);
   
   if (fe == null) {
      throw new FoamException("Element not found");
    }
   
   return fe;
}


private FeltElement findElement(FeltElement root,String name)
{
   int idx = name.indexOf(".");
   if (idx >= 0) {
      String head = name.substring(0,idx);
      String tail = name.substring(idx+1);
      FeltElement fe1 = findElement(root,head);
      if (fe1 == null) return null;
      FeltElement fe2 = findElement(fe1,tail);
      return fe2;
    }
   
   for (FoamElement fe3a : root.getChildren()) {
      FeltElement fe3 = (FeltElement) fe3a;
      if (fe3.getName().equals(name)) return fe3;
    }
   for (FoamElement fe4 : root.getChildren()) {
      FeltElement fe5 = findElement((FeltElement) fe4,name);
      if (fe5 != null) return fe5;
    }
   
   return null;
}


/********************************************************************************/
/*                                                                              */
/*      Parsing methods                                                         */
/*                                                                              */
/********************************************************************************/

@Override public FeltElement parseIntoSections(File f,FoamElementType typ)
{
   String enm = f.getName();
   int idx = enm.indexOf(".");
   if (idx > 0) enm = enm.substring(0,idx); 
   FeltElement root = new FeltElement(getProjectName(),
         "@#Specification." + enm,
         FoamElementType.DOCUMENT);   
   FeltSectionParser sectpar = new FeltSectionParser(this,f,typ,root);
   root = sectpar.parse();  // outline document
   return root;
}


@Override public FeltElement parseIntoSections(String name,String cnts)
{
   FeltSectionParser sectpar = new FeltSectionParser(name,cnts);
   FeltElement root = sectpar.parse();  // outline document
   return root;
}


/********************************************************************************/
/*                                                                              */
/*      Normalize document path                                                 */
/*                                                                              */
/********************************************************************************/

@Override public File getDocumentPath(String file) throws FoamException
{
   file = file.replace("/",File.separator);
   File f1 = new File(file);
   File root = new File(project_manager.getCurrentProjectDirectory());
   
   if (f1.isAbsolute()) {
      // make relative to projet
      f1 = IvyFile.getCanonical(f1);
      Path p1 = f1.toPath();
      Path p2 = root.toPath();
      try {
         Path p3 = p2.relativize(p1);
         f1 = p3.toFile();
       }
      catch (IllegalArgumentException e) {
         throw new FoamException("Path " + file + " is not in project");
       }
    }
   
   File f3 = findDocumentFile(root,f1);
   if (f3 == null) {
      throw new FoamException("File " + file + " not found");
    }
   
   f3 = IvyFile.getCanonical(f3);
   
   return f3;
}


private File findDocumentFile(File root,File given)
{
   Matcher m1 = RQMTS_ITEM.matcher(given.getPath());
   Matcher m2 = FEATURES_ITEM.matcher(given.getPath());
   if (m1.matches()) {
      given = new File("requirements." + given);
    }
   else if (m2.matches()) {
      given = new File("features." + given);
    }
   
   File f2 = new File(root,given.getPath());
   if (document_map.get(f2) != null) return f2;
   
   File par = given.getParentFile();
   if (par != null && !par.getName().equals("specification")) {
      File f1 = findDocumentFile(root,par);
      if (f1 != null) return f1;
    }
  
   String top = null;
   for (File par1 = given; par1 != null; par1 = par1.getParentFile()) {
      if (par1.getParentFile() == null) top = par1.getName();
    }
   String nm = given.getName();
   FoamDocumentType fdt = SPEC_FILES.get(nm);
   if (fdt != null && top == null || 
         top.equals("specification") ||
         top.equals(nm)) {
      File f6 = new File(root,"specification");
      File f7 = new File(f6,nm);
      if (f7.exists()) return f7;
      File f8 = new File(f6,nm + ".md");
      if (f8.exists()) return f8;
      return f7;
    }
   
   for (String s : FOAM_PROJECT_DIRS) {
      String k = s;
      int idx = k.lastIndexOf("/");
      if (idx > 0) {
         k = k.substring(idx+1);
       }
      if (top == null || top.equals(k)) {
         String [] dirs = s.split("/");
         File f4 = root;
         for (int i = 0; i < dirs.length; ++i) {
            f4 = new File(f4,dirs[i]);
          }
         File f5 = checkFile(f4,nm);
         if (f5 != null) return f5;
       }
    }
   
   return null;
}



private File checkFile(File dir,String name)
{
   File f1 = new File(dir,name);
   if (f1.exists()) return f1;
   
   // try ignoring the extension
   if (dir.exists() && dir.isDirectory()) {
      String nm = f1.getName();
      int idx = nm.indexOf(".");
      if (idx > 0) {
         // just get the main part of the name -- rest might be element id
         nm = nm.substring(0,idx);
       }
      String check = nm + ".";
      for (File f : dir.listFiles()) {
         if (f.getName().startsWith(check)) return f;
       }
    }
   
   return null;
}



/********************************************************************************/
/*                                                                              */
/*      Handle ignored files                                                    */
/*                                                                              */
/********************************************************************************/

@Override public boolean useFile(File f)
{
   return !ignoreFile(f);
}



boolean ignoreFile(File f) 
{
   String fnm = f.getPath();
   for (Pattern p : use_files) {
      Matcher m = p.matcher(fnm);
      if (m.matches()) return false;
    }
   for (Pattern p : ignore_files) {
      Matcher m = p.matcher(fnm);
      if (m.matches()) return true;
    }
   return false;
}



private void loadIgnores()
{
   ignore_files = new ArrayList<>();
   use_files = new ArrayList<>();
   
   try {
      File f1 = project_manager.getMetadataDirectory();
      File f2 = new File(f1,"Foam.ignores");
      if (!f2.exists()) return;
      
      try (BufferedReader br = new BufferedReader(new FileReader(f2))) {
         for ( ; ; ) {
            String ln = br.readLine();
            if (ln == null) break;
            ln = ln.trim();
            if (ln.isBlank() || ln.startsWith("#")) continue;
            Pattern p = convertIgnoreToPattern(ln);
            if (p != null) {
               if (ln.startsWith("!")) use_files.add(p);
               else ignore_files.add(p);
             }
          }
       }
      catch (IOException e) {
         IvyLog.logE("FELT","Problem reading ignores file",e);
       }
    }
   catch (FoamException e) {
      IvyLog.logE("FELT","Problem loading ignores file",e);
    }
}


private Pattern convertIgnoreToPattern(String glob)
{
   String pattern = glob.trim();
   
   // 1. Handle negation externally; strip leading '!' if present
   if (pattern.startsWith("!")) {
      pattern = pattern.substring(1);
    }
   
   // 2. Check if pattern is anchored to the root (contains '/' anywhere except the very end)
   int slashIndex = pattern.indexOf('/');
   boolean isAnchored = slashIndex != -1 && slashIndex < pattern.length() - 1;
   
   if (pattern.startsWith("/")) {
      pattern = pattern.substring(1);
    }
   
   // 3. Check if pattern matches directories only
   boolean dirOnly = pattern.endsWith("/");
   if (dirOnly) {
      pattern = pattern.substring(0, pattern.length() - 1);
    }
   
   StringBuilder regex = new StringBuilder();
   regex.append(isAnchored ? "^" : "(^|.*/)");
   
   // 4. Translate glob tokens to regex
   int i = 0;
   while (i < pattern.length()) {
      char c = pattern.charAt(i);
      switch (c) {
	 case '*':
	    if (i + 1 < pattern.length() && pattern.charAt(i + 1) == '*') {
	       // Handle '**/' vs '**'
	       if (i + 2 < pattern.length() && pattern.charAt(i + 2) == '/') {
		  regex.append("(.*/)?");
		  i += 2;
                }
	       else {
		  regex.append(".*");
		  i += 1;
                }
             }
	    else {
	       regex.append("[^/]*");
             }
	    break;
	 case '?':
	    regex.append("[^/]");
	    break;
	 case '[':
	    int closeBracket = pattern.indexOf(']', i);
	    if (closeBracket != -1) {
	       String charClass = pattern.substring(i, closeBracket + 1);
	       // Convert glob negation [!a-z] to regex negation [^a-z]
	       if (charClass.startsWith("[!")) {
		  charClass = "[^" + charClass.substring(2);
                }
	       regex.append(charClass);
	       i = closeBracket;
             }
	    else {
	       regex.append("\\[");
             }
	    break;
	 default:
	    // Escape regex metacharacters
	    if ("\\.^$+{}()|".indexOf(c) != -1) {
	       regex.append('\\');
             }
	    regex.append(c);
       }
      i++;
    }
   
   // 5. Anchor the end of the match
   if (dirOnly) {
      regex.append("(/.*)?$");
    }
   else {
      regex.append("($|/.*$)");
    }
   
   return Pattern.compile(regex.toString());
}


/********************************************************************************/
/*                                                                              */
/*      Get document information                                                */
/*                                                                              */
/********************************************************************************/

@Override public FoamDocumentType getDocumentType(String filename)
   throws FoamException
{
   File file = getDocumentPath(filename);
   DocumentInfo di = document_map.get(file);
   if (di == null) {
      throw new FoamException("File " + filename + " not found");
    }
   
   return di.getType();
}


@Override public Collection<File> getAllDocuments()
{
   return document_map.keySet();
}



/********************************************************************************/
/*                                                                              */
/*      Element methods                                                         */
/*                                                                              */
/********************************************************************************/

@Override public List<FoamElement> findRootElements()
         throws FoamException
{
   List<FoamElement> rslt = new ArrayList<>();
   Set<DocumentInfo> alldocs = new TreeSet<>();
   alldocs.addAll(document_map.values());
   for (DocumentInfo di : alldocs) {
      try {
         String fnm = di.getFile().getAbsolutePath();
         FoamElement root = getRootElement(fnm);
         rslt.add(root);
       }
      catch (FoamException e) {
         IvyLog.logE("FELT","Problem getting document root",e);
       }
    } 
   return rslt;
}


/********************************************************************************/
/*                                                                              */
/*      Get the complete text of a specification                                */
/*                                                                              */
/********************************************************************************/

@Override public String getSpecificationText(FoamDocumentType type)
{
   StringBuffer buf = new StringBuffer();
   
   for (DocumentInfo di : document_map.values()) {
      if (di.getType() == type) {
         if (!buf.isEmpty()) buf.append("\n\n");
         appendText(di,buf);
       }
    }
   
   return buf.toString();
}


private void appendText(DocumentInfo di,StringBuffer buf)
{
   IvyLog.logD("FELT","APPEND TEXT " + di.getFile() + " " +
         di.getType());
   
   switch (di.getType()) {
      case DESCRIPTION :
      case REQUIREMENTS :
      case FEATURES :
      case OVERVIEW :
      case ARCHITECTURE :
         // single file items
         if (di.getFile().exists()) {
            try {
               String cnts = IvyFile.loadFile(di.getFile());
               buf.append(cnts);
             }
            catch (IOException e) {
               IvyLog.logE("FELT","Problem reading specificaiton",e);
             }
          }
         break;
      case DESIGN :
         if (buf.isEmpty()) {
            addPrefix(DESIGN_PREFIX,buf);
          }
         addChildren(di,di.getRootElement(),true,buf);
         break;
      case TEST_CASE :
         if (buf.isEmpty()) {
            addPrefix(TEST_PREFIX,buf);
          }
         addChildren(di,di.getRootElement(),true,buf);
         break;
      case SCENARIO :
      case USER_INTERFACE :
      case LIBRARY :
         addChildren(di,di.getRootElement(),false,buf);
         break;
    }
}



private void addPrefix(String [] pfx,StringBuffer buf)
{
   for (String s : pfx) {
      buf.append(s);
      buf.append("\n");
    }
}


private void addChildren(DocumentInfo di,FeltElement fe,boolean pfx,StringBuffer buf)
{
   if (fe != null) {     
      for (FoamElement fce : fe.getChildren()) {
         FeltElement ce = (FeltElement) fce;
         File f1 = ce.getFile();
         if (f1 != di.getFile()) {
            try {
               String cnts = null;
               if (pfx) cnts = loadWithoutPrefix(f1);
               else  cnts = IvyFile.loadFile(f1);
               if (cnts == null || cnts.isBlank()) {
                  IvyLog.logE("FELT","Empty file " + f1);
                  continue;
                }
               if (!buf.isEmpty()) buf.append("\n");
               if (!pfx) {
                  buf.append("# FILE: " + f1.getName() + "\n");
                }
               buf.append(cnts);
             }
            catch (IOException e) {
               IvyLog.logE("FELT","Problem reading specification",e);
             }
          }
         else {
            addChildren(di,ce,pfx,buf);
          }
       }
    }
}


private String loadWithoutPrefix(File f1) throws IOException
{
   boolean inpfx = true;
   StringBuffer buf = new StringBuffer();
   
   try (BufferedReader br = new BufferedReader(new FileReader(f1))) {
      for ( ; ; ) {
         String ln = br.readLine();
         if (ln == null) break;
         if (inpfx) {
            if (ln.contains("END") && ln.contains("PREFIX")) inpfx = false;
          }
         else {
            buf.append(ln);
            buf.append("\n");
          }
       }
    }
   
   if (buf.isEmpty()) {
      return IvyFile.loadFile(f1);
    }
   
   return buf.toString();
}



/********************************************************************************/
/*                                                                              */
/*      DocumentInfo class to hold information about a document                 */
/*                                                                              */
/********************************************************************************/

private static class DocumentInfo implements Comparable<DocumentInfo> {

   private FeltElement document_root;
   private FoamDocumentType document_type;
   private File        document_file;
   
   DocumentInfo(File file,FoamDocumentType type) {
      document_root = null;
      document_type = type;
      document_file = file;
    }
   
   File getFile()                               { return document_file; }
   FoamDocumentType getType()                  { return document_type; }
   FeltElement getRootElement()                { return document_root; }
   FoamElementType getElementType() {
      try {
         return FoamElementType.valueOf(document_type.toString());
       }
      catch (IllegalArgumentException e) { }
      return FoamElementType.UNKNOWN;
    }
   
   void setRootElement(FeltElement fe)          { document_root = fe; }
   
   @Override public int compareTo(DocumentInfo di) {
      return document_file.getPath().compareTo(di.document_file.getPath());
    }
   
}       // end of inner class DocumentInfo






}       // end of class FeltManager




/* end of FeltManager.java */

