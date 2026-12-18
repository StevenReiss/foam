/********************************************************************************/
/*                                                                              */
/*              FspecManager.java                                               */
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



package edu.brown.cs.foam.fspec;

import edu.brown.cs.foam.foam.FoamSpecManager;
import edu.brown.cs.ivy.file.IvyLog;
import edu.brown.cs.ivy.xml.IvyXml;
import edu.brown.cs.ivy.xml.IvyXmlWriter;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.w3c.dom.Element;

import edu.brown.cs.foam.fide.FideSystem;
import edu.brown.cs.foam.film.FilmExpander;
import edu.brown.cs.foam.foam.FoamChangeRequest;
import edu.brown.cs.foam.foam.FoamChecker;
import edu.brown.cs.foam.foam.FoamElementManager;
import edu.brown.cs.foam.foam.FoamElement;
import edu.brown.cs.foam.foam.FoamException;
import edu.brown.cs.foam.foam.FoamLLMManager;
import edu.brown.cs.foam.foam.FoamProjectManager;

public class FspecManager implements FoamSpecManager, FoamChecker, FspecConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private FideSystem      foam_main;
private File            status_file;
private Map<File,DocumentStatus> document_map;
private String          java_style;

private static final Pattern TYPE_PAT = Pattern.compile(
      "(class|interface|enum)\\s+(\\p{Alpha}\\w*)\\s*(\\{|extends|implements)"
);




/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

public FspecManager(FideSystem sys)
{
   foam_main = sys;
   document_map = null;
   
   setProject();
}


/********************************************************************************/
/*                                                                              */
/*      Access methods                                                          */
/*                                                                              */
/********************************************************************************/

public void setProject()
{
   if (document_map != null) return;
   
   boolean save = false;
   FoamProjectManager hm = foam_main.getProjectManager();
   try {
      File mdir = hm.getMetadataDirectory();
      status_file = new File(mdir,"SyncStatus.xml"); 
      if (loadKnownStatus()) save = true;
    }
   catch (FoamException e) {
      // no project
    }
   
   FoamElementManager dm = foam_main.getElementManager();
   for (File f : dm.getAllDocuments()) {
      if (document_map.get(f) == null) {
         try {
            noteEdited(f.getPath());
          }
         catch (FoamException e) {
            IvyLog.logE("FSPEC","Problem handling new file",e);
          }
       }
    }
   
   if (save) saveKnownStatus();
}




/********************************************************************************/
/*                                                                              */
/*      Return document status information                                      */
/*                                                                              */
/********************************************************************************/

@Override public void getStatus(String filename,IvyXmlWriter xw) 
      throws FoamException
{
   FoamElementManager dm = foam_main.getElementManager();
   
   if (filename == null) {
      List<FoamElement> elts = dm.findRootElements();
      for (FoamElement fe : elts) {
         try {
            File filnm = dm.getDocumentPath(fe.getName());
            outputStatus(filnm,xw);
          }
         catch (FoamException e) {
            IvyLog.logE("FSPEC",
                  "Problem getting document path for " + fe.getName(),e);
          }
       }
    }
   else {
      File filnm = dm.getDocumentPath(filename);
      outputStatus(filnm,xw);
    }
}


private void outputStatus(File file,IvyXmlWriter xw) throws FoamException
{
   DocumentStatus ds = document_map.get(file);
   
   if (ds != null) {
      ds.outputXml(xw);
    }
}



/********************************************************************************/
/*                                                                              */
/*      Save/restore project status                                             */
/*                                                                              */
/********************************************************************************/

private boolean loadKnownStatus()
{
   if (status_file == null) return false;
   
   document_map = new HashMap<>();
   List<DocumentStatus> changed = new ArrayList<>();
   Element xml = IvyXml.loadXmlFromFile(status_file);
   for (Element xdoc : IvyXml.children(xml,"DOCUMENT")) {
      try {
         DocumentStatus ds = new DocumentStatus(xdoc);
         document_map.put(ds.getDocument(),ds);
         if (ds.checkChanged()) changed.add(ds);
       }
      catch (FoamException fe) {
         // file went away
       }
    }
   
   boolean rslt = false;
   for (DocumentStatus ds : changed) {
      updateStatus(ds);
      rslt = true;
    }
  
   return rslt;
}


private void saveKnownStatus()
{
   if (status_file == null) return;
   
   try (IvyXmlWriter xw = new IvyXmlWriter(status_file)) {
      xw.begin("DOCUMENTS");
      for (DocumentStatus ds : document_map.values()) {
         ds.outputXml(xw);
       }
      xw.end("DOCUMENTS");
    }
   catch (IOException e) {
      IvyLog.logE("FSPEC","Problem saving document status",e);
    }
}


/********************************************************************************/
/*                                                                              */
/*      Handle file edited (or created)                                         */
/*                                                                              */
/********************************************************************************/

@Override public void noteEdited(String file) throws FoamException
{
   IvyLog.logD("FSPEC","Note " + file + " edited");
   
   FoamElementManager dm = foam_main.getElementManager();
   File df = dm.getDocumentPath(file);
   DocumentStatus ds = document_map.get(df);
   if (ds == null) {
      IvyLog.logD("FSPEC","File added for syncing");
      ds = new DocumentStatus(df);
      document_map.put(df,ds);
    }
   ds.noteEdited();
   saveKnownStatus();
}




/********************************************************************************/
/*                                                                              */
/*      Handle automatic transformations using LLM                              */
/*                                                                              */
/********************************************************************************/

@Override public void mapSpecification(FoamDocumentType source, 
      FoamDocumentType target,
      boolean preserve) 
   throws FoamException
{
   FoamElementManager dm = foam_main.getElementManager();
   FoamLLMManager llmer = foam_main.getLLMManager();
   String cmdname = source.toString() + "-" + target.toString();
   String prompt = llmer.getPrompt(cmdname);
   if (prompt == null) {
      throw new FoamException("Illegal mapping");
    }
   Set<String> priorerrors = new HashSet<>();
   
   Map<String,String> context = new HashMap<>();
   String src = dm.getSpecificationText(source);
   context.put("SOURCE",src);
   if (preserve) {
      String tgt = dm.getSpecificationText(target);
      if (!tgt.isBlank()) {
         context.put("TARGET",tgt);
       }
    }
   if (java_style != null) context.put("STYLE",java_style);
   prompt = FilmExpander.expand(prompt,context);
   
   String ask = prompt;
   boolean doneerrs = false;
   for (int i = 0; i < 4; ++i) {
      if (ask == null || ask.isEmpty()) {
         IvyLog.logE("FSPEC","Null query " + i + " " + doneerrs + " " +
               prompt);
         break;
       }
      Element rslt = llmer.sendQuery(ask);
      String reask = null;
      List<String> errors = useAndCheckResult(rslt,source,target);
      if (doneerrs) errors = null;
      if (errors != null) {
         String reprompt = llmer.getPrompt("ERROR-" + target.toString());
         if (reprompt == null) errors.clear();
         for (Iterator<String> it = errors.iterator(); it.hasNext(); ) {
            String e = it.next();
            if (!e.startsWith("*") && !priorerrors.add(e)) {
               IvyLog.logD("FSPEC","Remove duplicate error " + e);
               it.remove();
             }
          }
         if (!errors.isEmpty()) {
            StringBuffer buf = new StringBuffer();
            buf.append(reprompt);
            for (String s : errors) {
               if (s.startsWith("*")) s = s.substring(1).trim();
               buf.append("\n * " + s + "\n");
             }
            reask = buf.toString();
          }
       }
      if ((reask == null || reask.isBlank()) && !doneerrs) {
         reask = llmer.getPrompt("CHECK-" + target.toString());
         if (reask == null) break;
         if (reask.isBlank()) {
            IvyLog.logE("FSPEC","Requery problem " + reask + " " +
                  "CHECK-" + target.toString());
            break;   
          }
         doneerrs = true;
       }
      else if (doneerrs) break;
      
      ask = reask;
    }
}


private List<String> useAndCheckResult(Element rslt,
      FoamDocumentType source,
      FoamDocumentType target) 
   throws FoamException
{  
   List<String> requery = null;
   FoamElementManager dm = foam_main.getElementManager();
   File srcfile = getBaseForType(source);   
   File tgtfile = getBaseForType(target);  
   String cnts = IvyXml.getTextElement(rslt,"RESPONSE");
   
   switch (target) {
      case DESIGN :
         FoamElement root = dm.parseIntoSections("Design",cnts);
         if (root.getChildren().size() == 1) {
            root = root.getChildren().get(0);
          }
         for (FoamElement child : root.getChildren()) {
            String nm = child.getLongName();
            if (nm.toUpperCase().contains("ARCHITECTURE")) {
               File f1 = getBaseForType(FoamDocumentType.ARCHITECTURE);
               dm.updateDocument(f1.getPath(),child.getContent());
               updateFrom(srcfile,f1);
             }
            else if (nm.toUpperCase().contains("OVERVIEW")) {
               File f1 = getBaseForType(FoamDocumentType.OVERVIEW);
               dm.updateDocument(f1.getPath(),child.getContent());
               updateFrom(srcfile,f1);
             }
            else {
               Map<String,String> code = getCode(rslt);
               String check = null;
               IvyLog.logD("FSPEC","Parsed design " + code);
               for (Map.Entry<String,String> ent : code.entrySet()) {
                  String fnm = ent.getKey();
                  if (fnm.equals("*")) {
                     check = ent.getValue();
                     continue;
                   }
                  File f1 = new File(tgtfile,fnm);
                  try (FileWriter fw = new FileWriter(f1)) {
                     for (String s : DESIGN_PREFIX) {
                        fw.write(s);
                        fw.write("\n");
                      }
                     fw.write("\n\n");
                     fw.write(ent.getValue());
                     fw.write("\n");
                   }
                  catch (IOException e) {
                     IvyLog.logE("FSPEC","Problem writing code file",e);
                   }
                }
               if (check != null) {
                  FspecCodeChecker fcc = new FspecCodeChecker(check);
                  requery = fcc.process();
                }
               dm.updateDocument(tgtfile.getPath(),null);
               updateFrom(srcfile,tgtfile);
             }
          }
         break;
      case REQUIREMENTS :
      case DESCRIPTION :
      case FEATURES :
      case OVERVIEW :
      case ARCHITECTURE :
         dm.updateDocument(tgtfile.getPath(),cnts);
         updateFrom(srcfile,tgtfile);
         break;
      case LIBRARY :
      case RESOURCE :
      case SCENARIO :
         break;
      case TEST_CASE :
         Map<String,String> code = getCode(rslt);
         IvyLog.logD("FSPEC","Parsed test cases: " + code);
         for (Map.Entry<String,String> ent : code.entrySet()) {
            String fnm = ent.getKey();
            if (fnm.equals("*")) continue;
            File f1 = new File(tgtfile,fnm);
            try (FileWriter fw = new FileWriter(f1)) {
               for (String s : TEST_PREFIX) {
                  fw.write(s);
                  fw.write("\n");
                }
               fw.write("\n\n");
               fw.write(ent.getValue());
               fw.write("\n");
             }
            catch (IOException e) {
               IvyLog.logE("FSPEC","Problem writing test file",e);
             }
          }
         dm.updateDocument(tgtfile.getPath(),null);
         updateFrom(srcfile,tgtfile);
         break;
      case USER_INTERFACE :
         File f1 = new File(tgtfile.getPath(),"limba.md");
         try (FileWriter fw = new FileWriter(f1)) {
            fw.write(cnts);
          }
         catch (IOException e) {
            IvyLog.logE("FSPEC","Problem writing UI file",e);
          }
         dm.updateDocument(tgtfile.getPath(),cnts);
         updateFrom(srcfile,tgtfile);
         break;
    }
   
   return requery;
}


private void updateFrom(File srcfile,File tgtfile)
{
   DocumentStatus fdoc = document_map.get(srcfile);
   DocumentStatus tdoc = document_map.get(tgtfile);
   tdoc.noteFrom(fdoc);
}


private File getBaseForType(FoamDocumentType type) throws FoamException
{
   FoamProjectManager pm = foam_main.getProjectManager();
   File proj = new File(pm.getCurrentProjectDirectory());
   String nm = SPEC_TYPES.get(type);
   File file = new File(proj,nm);
   if (!file.exists() || !file.isDirectory()) {
      File specdir = pm.getSpecificationDirectory();
      file = new File(specdir,nm);
    }
   
   return file;
}



/********************************************************************************/
/*                                                                              */
/*      Handle edit requests                                                    */
/*                                                                              */
/********************************************************************************/

@Override public String editSpecification(String elt,String edit)
   throws FoamException
{
   FoamElementManager em = foam_main.getElementManager();
   FoamLLMManager llmer = foam_main.getLLMManager();
   
   FoamDocumentType srctyp = em.getDocumentType(elt);
   String prompt = llmer.getPrompt("EDIT-" + srctyp);
   if (prompt == null) {
      prompt = llmer.getPrompt("EDIT");
    }
   
   Map<String,String> context = new HashMap<>();
   String src = em.getSpecificationText(srctyp);
   context.put("SOURCE",src);
   context.put("ELEMENT",elt);
   int idx = elt.lastIndexOf(".");
   if (idx > 0) {
      context.put("ENAME",elt.substring(idx+1));
    }
   else {
      context.put("ENAME",elt);
    }
   
   if (java_style != null) context.put("STYLE",java_style);
   context.put("EDIT",edit);
   
   String query = FilmExpander.expand(prompt,context);
   
   Element rslt = llmer.sendQuery(query);
   useAndCheckResult(rslt,srctyp,srctyp);
   
   String edited = em.getSpecificationText(srctyp);
   
   return edited;
}


/********************************************************************************/
/*                                                                              */
/*      Parsing Java Interface files                                            */
/*                                                                              */
/********************************************************************************/

private Map<String,String> getCode(Element xmlresp)
{
   Map<String,String> rslt = new HashMap<>();
   
   String resp = IvyXml.getTextElement(xmlresp,"RESPONSE");
   List<String> jcodes = new ArrayList<>();
   for (Element jelt : IvyXml.children(xmlresp,"JAVA")) {
      jcodes.add(IvyXml.getText(jelt));
    }
   if (jcodes == null || jcodes.isEmpty()) return null;
   String prefix = getPrefix(resp);
   StringBuffer code = new StringBuffer();
   
   for (String s : DESIGN_PREFIX) {
      code.append(s);
      code.append("\n");
    }
   code.append("\n\n");
   
   if (prefix != null) {
      code.append(prefix);
    }
   
   for (String jc : jcodes) {
      String nm = "";
      code.append("\n\n");
      int idx = jc.indexOf("{");
      boolean embed = true;
      if (idx > 0) {
         Matcher m = TYPE_PAT.matcher(jc);
         if (m.find()) {
            if (m.start() < idx) {
               nm = m.group(2);
               embed = false;
             }
          }
         if (nm != null && !nm.isBlank()) {
            String fnm = nm + ".java";
            rslt.put(fnm,jc);
          }
       }
      if (embed) {
         IvyLog.logD("FSPEC","Code skipped: " + jc);
       }
      else {
         jc = jc.replace("##","//");
//       jc = jc.replaceAll("^\\*\\* ","//*");
         code.append(jc);
       }
    }
   
   rslt.put("*",code.toString());
   
   return rslt;
}



private String getPrefix(String resp)
{
   StringBuffer buf = new StringBuffer();
   buf.append("/**\n");
   
   try (BufferedReader br = new BufferedReader(new StringReader(resp))) {
      boolean incode = false;
      for ( ; ; ) {
         String line = br.readLine();
         if (line == null) break;
         if (line.startsWith("```")) {
            if (incode) {
               incode = false;
               continue;
             }  
            else {
               incode = true;
               continue;
             }
          }
         else if (!incode) {
            line = line.replace("*/","@/");
            buf.append(" * " + line + "\n");
          }
       }
    }
   catch (IOException e) {
      IvyLog.logE("SPECER","Unexpected I/O exception",e);
    }
   
   buf.append(" */\n");
   
   return buf.toString();
}


/********************************************************************************/
/*                                                                              */
/*      Other calls                                                             */
/*                                                                              */
/********************************************************************************/



@Override public void synchronizeSpecifications(String arg0,String arg1,String arg2)
{
   // method body goes here
}






@Override public boolean isDocumentUpToDate(String arg0,String arg1)
{
   // method body goes here

   return false;
}






@Override public boolean isSufficientForTestGeneration(String arg0,String arg1)
{
   // method body goes here

   return false;
}






@Override public boolean isSufficientForVerificationGeneration(String arg0,String arg1)
{
   // method body goes here

   return false;
}






@Override public boolean isSufficientForCodeGeneration(String arg0,String arg1)
{
   // method body goes here

   return false;
}






@Override public boolean performExtensibleCheck(String arg0,String arg1,String arg2)
{
   // method body goes here

   return false;
}






@Override public List<FoamChangeRequest> checkCompletenessAndConsistency(String arg0,String arg1)
{
   // method body goes here

   return null;
}



/********************************************************************************/
/*                                                                              */
/*      Propogate status changes                                                */
/*                                                                              */
/********************************************************************************/

private void updateStatus(DocumentStatus changed)
{ 
   for (DocumentStatus ds : document_map.values()) {
      if (ds == changed) continue;
      if (ds.outOfDate(changed)) {
         updateStatus(ds);
       }
    }
}



/********************************************************************************/
/*                                                                              */
/*      Document Status information                                             */
/*                                                                              */
/********************************************************************************/

private class DocumentStatus {

   private File for_document;
   private FoamDocumentStatus cur_status;
   private File updated_from;                   // source document
   private long modified_time;                  // time stamp of source document 
   private long updated_time;                   // time stamp after update
   
   DocumentStatus(File f) {
      for_document = f;
      cur_status = FoamDocumentStatus.EDITED;
      updated_from = null;
      modified_time = 0;
      updated_time = System.currentTimeMillis();
      if (f.isDirectory()) {
         FoamElementManager fm = foam_main.getElementManager();
         int ct = 0;
         for (File f1 : f.listFiles()) {
            if (fm.useFile(f1)) {
               updated_time = Math.max(updated_time,f1.lastModified());
               ++ct;
             }
          }
         if (ct == 0) {
            cur_status = FoamDocumentStatus.EMPTY;
            updated_time = 0;
          }
       }
      
    }
   
   DocumentStatus(Element xml) throws FoamException {
      String fnm = IvyXml.getAttrString(xml,"FILE");
      FoamElementManager dm = foam_main.getElementManager();
      for_document = dm.getDocumentPath(fnm);
      cur_status = IvyXml.getAttrEnum(xml,"STATUS",FoamDocumentStatus.UNKNOWN);
      updated_time = IvyXml.getAttrLong(xml,"TIME");
      updated_from = null;
      modified_time = 0;
      String unm = IvyXml.getAttrString(xml,"FROM");
      if (unm != null) {
         try {
            updated_from = dm.getDocumentPath(unm);
            modified_time = IvyXml.getAttrLong(xml,"MODIFIED");
          }
         catch (FoamException fe) { 
            // from file disappeared
          }
       }
      if (for_document.lastModified() > updated_time) {
         noteEdited();
       }
    }
   
   boolean checkChanged() {
      long lm = 0;
      if (for_document.isFile()) {
         File f1 = new File(for_document,MODIFIED_NAME);
         lm = f1.lastModified();
       }
      else {
         lm = for_document.lastModified();
       }
      
      if (lm <= updated_time) return false;
      noteEdited();
      return true;
    }
   
   File getDocument()                                   { return for_document; }
   long getUpdatedTime() {
      if (updated_from == null) return modified_time;
      DocumentStatus ds = document_map.get(updated_from);
      if (ds == null) return modified_time;
      return ds.getUpdatedTime();
    }
   
   boolean outOfDate(DocumentStatus ds) {
      if (updated_from == ds.getDocument()) {
         updated_from = null;
         updated_time = 0;
         cur_status = FoamDocumentStatus.OUT_OF_DATE;
         return true;
       }
      return false;
}
   
   void outputXml(IvyXmlWriter xw) {
      FoamElementManager dm = foam_main.getElementManager();
      xw.begin("DOCUMENT");
      xw.field("FILE",for_document);
      try {
         xw.field("TYPE",dm.getDocumentType(for_document.getPath()));
       }
      catch (FoamException e) { }
      xw.field("STATUS",cur_status);
      xw.field("TIME",updated_time);
      if (updated_from != null) {
         xw.field("FROM",updated_from);
         xw.field("MODIFIED",modified_time);
       }
      try {
         FoamDocumentType typ = dm.getDocumentType(for_document.getPath());
         xw.field("TYPE",typ);
       }
      catch (FoamException e) {
         IvyLog.logE("Not document type for " + for_document);
       }
      xw.end("DOCUMENT");
    }
   
   void noteFrom(DocumentStatus ds) {
      cur_status = FoamDocumentStatus.UPDATED;
      updated_from = ds.getDocument();
      modified_time = ds.getUpdatedTime();
    }
   
   void noteEdited() {
      long lm = getLastMod(for_document);
      if (updated_time >= lm) {
         return;
       }
      cur_status = FoamDocumentStatus.EDITED;
      updated_time = lm;
      updated_from = null;
      modified_time = 0;
    }
   
   private long getLastMod(File f1) {
      FoamElementManager em = foam_main.getElementManager();
      long lm = 0;
      if (!em.useFile(f1)) return lm;
      if (f1.isDirectory()) {
         for (File f : f1.listFiles()) {
            long lm1 = getLastMod(f);
            lm = Math.max(lm,lm1);
          }
       }
      else {
         lm = f1.lastModified();
       }
      return lm;
    }
   
}       // end of inner class DocumentStatus





}       // end of class FspecManager




/* end of FspecManager.java */

