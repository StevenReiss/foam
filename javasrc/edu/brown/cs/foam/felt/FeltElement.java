/********************************************************************************/
/*                                                                              */
/*              FeltElement.java                                                */
/*                                                                              */
/*      Implmentation of a FoamElement                                          */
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

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

import edu.brown.cs.foam.foam.FoamElement;
import edu.brown.cs.ivy.file.IvyLog;
import edu.brown.cs.ivy.xml.IvyXmlWriter;

class FeltElement implements FoamElement, FeltConstants
{


/********************************************************************************/
/*                                                                              */
/*      Private Storage                                                         */
/*                                                                              */
/********************************************************************************/

private String          element_project;
private String          element_name;
private String          long_name;
private FoamElementType element_type;
private String          element_content;
private FeltElement     element_parent;
private File            element_file;
private List<FeltElement> element_children;
private int             start_line;
private int             end_line;
private int             element_level;


/********************************************************************************/
/*                                                                              */
/*      Constructors                                                            */
/*                                                                              */
/********************************************************************************/

FeltElement(String name,FoamElementType type,FeltElement parent)
{
   element_project = null;
   element_name = name;
   long_name = null;
   element_type = type;
   element_content = "";
   element_parent = parent;
   element_children = null;
   element_file = null;
   start_line = 0;
   end_line = 0;
   element_level = 0;
   if (element_parent != null) {
      element_parent.addChild(this);
      element_level = element_parent.element_level+1;
      element_project = parent.element_project;
    }
}


FeltElement(String proj,String name,FoamElementType type)
{
   element_project = proj;
   element_name = name;
   long_name = null;
   element_type = type;
   element_content = "";
   element_parent = null;
   element_children = null;
   element_file = null;
   start_line = 0;
   end_line = 0;
   element_level = 0;
}



/********************************************************************************/
/*                                                                              */
/*      Access methods                                                          */
/*                                                                              */
/********************************************************************************/

@Override public String getName()               { return element_name; }
@Override public void setName(String name)
{
   element_name = name;
}


@Override public String getLongName()           { return long_name; }
@Override public void setLongName(String name)
{
   long_name = name;
}


@Override public FoamElementType getType()      { return element_type; }
@Override public void setType(FoamElementType typ)
{
   element_type = typ;
}


@Override public String getContent()            { return element_content; }
@Override public void setContent(String cnt)
{
   element_content = cnt;
   // might want to mark doc as changed and needs to be written
}

void appendLine(String cnt)
{
   if (element_content == null) element_content = "";
   else if (!element_content.isBlank()) element_content += " ";
   element_content += cnt.trim();
}


void append(String cnt)
{
   if (element_content == null) element_content = cnt;
   else element_content += cnt + "\n";
}


@Override public FeltElement getParent()        { return element_parent; }
@Override public void setParent(FoamElement par)
{
   element_parent = (FeltElement) par;
}



@Override public List<FoamElement> getChildren()
{
   if (element_children == null) {
      return Collections.emptyList();
    }
   return new ArrayList<>(element_children);
}


@Override public void setChildren(List<FoamElement> chld)
{
   element_children = new ArrayList<>();
   for (FoamElement fe : chld) {
      element_children.add((FeltElement) fe);
    }
}

private void addChild(FeltElement fe) {
   if (element_children == null) {
      element_children = new ArrayList<>();
    }
   if (element_children.contains(fe)) {
      IvyLog.logD("FELT","Dup child");
      return;
    }
   element_children.add(fe);
}


void setStartLine(int start)
{
   start_line = start;
   end_line = start+1;
}

void setEndLine(int end)
{
   end_line = end;
}


/********************************************************************************/
/*                                                                              */
/*      Compute full name                                                       */
/*                                                                              */
/********************************************************************************/

@Override public String getFullName()
{
   FeltElement par = element_parent;
   if (element_type == FoamElementType.OUTLINE_PORTION) {
      while (par != null && 
            par.element_type == FoamElementType.OUTLINE_PORTION) {
         par = par.getParent();
       }
    }
   if (par == null) return getName();
   else return par.getFullName() + "." + getName();
}


File getFile()
{
   if (element_file == null && element_parent != null) {
      element_file = element_parent.getFile();
    }
   return element_file;
}


void setFile(File file)
{
   element_file = file;
}



/********************************************************************************/
/*                                                                              */
/*      Output methods                                                          */
/*                                                                              */
/********************************************************************************/

private String getId()
{
   return "E_" + Math.abs(hashCode());
}


@Override public void outputXml(IvyXmlWriter xw)
{
   xw.begin("ELEMENT");
   xw.field("ID",getId());
   xw.field("NAME",element_name);
   xw.field("TYPE",element_type);
   xw.field("BASSTYPE","FOAM_" + element_type.toString());
   if (element_parent != null) {
      xw.field("PARENTNAME",element_parent.getName());
      xw.field("PARENTID",element_parent.getId());
    }
   if (long_name != null) {
      xw.field("LONGNAME",long_name);
    }
   xw.field("FULLNAME",getFullName());
   xw.field("STARTLINE",start_line);
   xw.field("ENDLINE",end_line);
   xw.field("FILE",getFile());
   xw.field("LEVEL",element_level);
   xw.field("PROJECT",element_project);
   
   if (element_children != null) {
      for (FeltElement fe : element_children) {
         fe.outputXml(xw);
       }
    }
   xw.end("ELEMENT");
}


@Override public JSONObject outputJson()
{
   JSONObject obj = new JSONObject();
   obj.put("ID",getId());
   obj.put("NAME",element_name);
   obj.put("TYPE",element_type);
   if (element_parent != null) {
      JSONObject par = new JSONObject();
      par.put("NAME",element_parent.getName());
      par.put("ID",element_parent.getId());
      obj.put("PARENT",par);
    }
   if (long_name != null) {
      obj.put("LONGNAME",long_name);
    }
   obj.put("FULLNAME",getFullName());
   obj.put("STARTLINE",start_line);
   obj.put("ENDLINE",end_line);
   obj.put("FILE",getFile());
   obj.put("CONTENT",element_content);
   if (element_children != null) {
      JSONArray arr = new JSONArray();
      for (FeltElement fe : element_children) {
         arr.put(fe.outputJson());
       }
      obj.put("CHILDREN",arr);
    }
   
   return obj;
}



@Override public JSONObject outputList()
{
   JSONObject obj = new JSONObject();
   obj.put("ID",getId());
   obj.put("NAME",element_name);
   obj.put("TYPE",element_type);
   if (element_children != null) {
      JSONArray arr = new JSONArray();
      for (FeltElement fe : element_children) {
         JSONObject co = new JSONObject();
         co.put("NAME",fe.getName());
         arr.put(co);
       }
      obj.put("CHILDREN",arr);
    }
   
   return obj;
}

}       // end of class FeltElement




/* end of FeltElement.java */

